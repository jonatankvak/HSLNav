package com.proj.hslnav.core.data.ongoing

import android.util.Log
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.MatchedRide
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Match again once if finishing or a new journey made the matches outdated meanwhile. */
private const val MAX_ANSWER_ATTEMPTS = 2

/**
 * Keeps the one **Ongoing Journey**: what was recorded, its copy in the **Durable Store**, how its
 * **Rides** match, and the [state] the player sees.
 *
 * Every function can be called at any time and from any thread. Changes from the screen, the location
 * stream and the feed never overlap, and leaving the screen does not stop one halfway. Matching takes
 * longer the longer the journey is, so it works on a copy and recording never waits for it. Matches that
 * are outdated by then change nothing.
 */
internal class OngoingJourneyJournal(
    private val store: OngoingJourneyStore,
    private val journeys: JourneyDurableStore,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    private val dispatcher: CoroutineDispatcher,
    applicationScope: CoroutineScope,
) {
    private val _state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)

    /** The first collection reads the saved journey, if nothing else has done so yet. */
    val state: StateFlow<OngoingJourneyState> = _state.asStateFlow()

    private val show: (OngoingJourney) -> Unit = { _state.value = OngoingJourneyState.Active(it) }
    private val matching = RideMatching(diagnostics, dispatcher)
    private val lock = Mutex()
    private var current: JournalEntry? = null
        set(value) {
            field = value
            if (value != null) show(value.journey) else _state.value = OngoingJourneyState.None
        }

    /** Dismissed, but still in the **Durable Store** because deleting it failed. */
    private var undeleted: OngoingJourneyRecord? = null

    init {
        applicationScope.launch {
            _state.subscriptionCount.first { it > 0 }
            change { }
        }
    }

    /** Begins a new journey unless one is not over yet. Fails when it cannot be saved. */
    suspend fun begin(): Result<Unit> = change { entry ->
        if (entry != null && entry.phase !is OngoingJourneyPhase.Ended) return@change Result.success(Unit)
        OngoingJourneyRecord.create(store, UUID.randomUUID().toString(), clock.nowMillis())
            .onFailure(diagnostics::report)
            .map { record ->
                current = JournalEntry(record, journeys, clock, diagnostics, show)
                diagnostics.log(DiagnosticEvent.JourneyStarted(record.id))
            }
    }

    /** Does nothing when tracking is already over. */
    suspend fun finish() {
        change { it?.finish(clock.nowMillis(), isAutomatic = false) }
    }

    /** Records an answer for the **Undecided Ride** starting near [rideStartedAtEpochMillis]. */
    suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) {
        repeat(MAX_ANSWER_ATTEMPTS) {
            val snapshot = change { it?.latestMatches }
                ?: change { it?.copyToMatch() }?.let { matching.match(it) }
                ?: return
            if (change { it?.answer(snapshot, rideStartedAtEpochMillis, choice) } != false) return
        }
    }

    /** Deletes the journey once it has ended. */
    suspend fun dismiss() = change { entry ->
        if (entry?.phase is OngoingJourneyPhase.Ended) {
            if (!entry.record.delete()) undeleted = entry.record
            current = null
        }
    }

    /**
     * Tries again what failed before, for example because the phone was full. Once the journey has ended,
     * nothing else does. Also loads the saved journey if that has not been done yet.
     */
    suspend fun saveWhatIsMissing() = change { entry ->
        entry?.record?.save()
        if (undeleted?.delete() == true) undeleted = null
    }

    /**
     * Call this when a new live vehicle feed is opened, so that the time since the last recorded step
     * counts as offline. Returns the last known position.
     */
    suspend fun openFeed(): GeoPoint? = change { entry ->
        entry?.record?.openFeed(clock.nowMillis())
        entry?.record?.lastFix?.position
    }

    suspend fun addLocation(location: LocationState) {
        change { it?.addLocation(location) }
    }

    suspend fun addVehicles(vehicles: LiveVehicles) {
        change { it?.addVehicles(vehicles) }
    }

    /**
     * Saves what was recorded since the last time. While tracking, it also shows the **Rides** and finishes
     * a journey that is over by itself.
     *
     * @param followed the vehicles that the feed follows now.
     * @return the vehicles that it should follow next.
     */
    suspend fun showRides(followed: Set<LiveVehicleId>): Set<LiveVehicleId> {
        val copy = change { entry ->
            entry?.saveSteps(followed)
            entry?.takeIf { it.phase is OngoingJourneyPhase.Tracking }?.copyToMatch()
        }
        val snapshot = copy?.let { matching.match(it) } ?: return followed
        change { it?.showMatches(snapshot) }
        return snapshot.matches.vehiclesToFollow
    }

    /**
     * Verifies the **Rides** of a finished journey, and accepts them unless a **Pending Ride** holds them
     * back. Where the vehicles are now can show whether its unseen part is right, so without a [search] it
     * can return one first. Then open a feed for it, and call this again until it returns null.
     */
    suspend fun settleRides(search: VehicleSearch? = null): VehicleSearch? {
        if (search != null && change { it?.isWaitingFor(search, clock) } == true) return search
        val copy = change { entry ->
            entry?.takeIf { it.phase is OngoingJourneyPhase.Settling }?.run {
                if (search != null) saveSteps(search.vehicles)
                copyToMatch()
            }
        }
        val snapshot = copy?.let { matching.match(it) }
        return change { entry ->
            val newSearch = if (search == null && snapshot != null) entry?.searchFor(snapshot, clock) else null
            if (newSearch == null) entry?.settle(snapshot)
            newSearch
        }
    }

    /** The work grows with the length of the journey, so it never runs on the caller's thread. */
    private suspend fun <T> change(block: suspend (JournalEntry?) -> T): T =
        withContext(NonCancellable + dispatcher) {
            lock.withLock {
                if (_state.value == OngoingJourneyState.Loading) {
                    current = OngoingJourneyRecord.load(store)
                        ?.let { JournalEntry(it, journeys, clock, diagnostics, show) }
                }
                block(current)
            }
        }
}

/** The [vehicles] that have to be seen again near [position] before the **Rides** can be settled. */
internal data class VehicleSearch(
    val position: GeoPoint,
    val vehicles: Set<LiveVehicleId>,
    val startedAtElapsedMillis: Long,
)

/** Null when seeing vehicles again changes nothing, or when nobody knows where to look. */
private fun JournalEntry.searchFor(snapshot: MatchedSnapshot, clock: DeviceClock): VehicleSearch? {
    if (phase !is OngoingJourneyPhase.Settling || !snapshot.isCurrentFor(record)) return null
    return snapshot.vehiclesToLookFor(clock.nowMillis())?.let { vehicles ->
        record.lastFix?.let { fix ->
            record.openFeed(clock.nowMillis())
            VehicleSearch(fix.position, vehicles, clock.elapsedMillis())
        }
    }
}

/** False when the journey is no longer waiting, for example after an answer that decided everything. */
private fun JournalEntry.isWaitingFor(search: VehicleSearch, clock: DeviceClock): Boolean =
    phase is OngoingJourneyPhase.Settling &&
        record.isWaitingFor(
            awaited = search.vehicles,
            waitedMillis = clock.elapsedMillis() - search.startedAtElapsedMillis,
            nowMillis = clock.nowMillis(),
        )

/** What there is to match, copied so that recording can go on meanwhile. */
internal data class RecordedJourney(val id: String, val phase: OngoingJourneyPhase, val rideLog: RideLog)

/** Matches copies of the journey outside the lock of the journal, and logs only what is new about them. */
private class RideMatching(private val diagnostics: Diagnostics, private val dispatcher: CoroutineDispatcher) {
    private val matcher = RideMatcher()
    private val lastOutcome = AtomicReference<DiagnosticEvent.RidesMatched?>(null)
    private val hasReportedFailure = AtomicBoolean(false)

    /** Returns null when matching failed. */
    suspend fun match(recorded: RecordedJourney): MatchedSnapshot? = withContext(dispatcher) {
        val rideLog = recorded.rideLog
        val startedAt = System.nanoTime()
        try {
            val matches = matcher.match(rideLog)
            val outcome = matches.toDiagnosticEvent(recorded, (System.nanoTime() - startedAt) / 1_000_000L)
            if (!outcome.hasSameOutcomeAs(lastOutcome.getAndSet(outcome))) diagnostics.log(outcome)
            MatchedSnapshot(recorded.id, rideLog.isFinished, rideLog.isOfflineNow, matches)
        } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
            // A bug in matching must not stop the recording. The log can be matched again later.
            Log.e("OngoingJourney", "Matching failed", failure)
            // The same log usually fails again every few seconds.
            if (!hasReportedFailure.getAndSet(true)) diagnostics.report(failure)
            null
        }
    }
}

/** Says how matching went, but not which vehicles, routes or stops were involved. */
private fun RideMatches.toDiagnosticEvent(recorded: RecordedJourney, durationMillis: Long) =
    DiagnosticEvent.RidesMatched(
        journeyId = recorded.id,
        phase = recorded.phase.stableName,
        rides = rides.map { it.status.name },
        modes = rides.mapNotNull { it.options.first().vehicle?.mode?.name },
        undecidedCount = rides.count(MatchedRide::needsAnswer),
        rejected = rejected.map { it.reason.name },
        locationCount = recorded.rideLog.fixes.size,
        vehiclePositionCount = recorded.rideLog.vehicleSightings.size,
        durationMillis = durationMillis,
    )
