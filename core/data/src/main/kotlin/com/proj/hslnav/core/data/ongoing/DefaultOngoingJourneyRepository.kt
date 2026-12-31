package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/** About as often as a new location arrives. */
private const val MATCH_INTERVAL_MILLIS = 5_000L

private const val CHECK_FEED_MILLIS = 1_000L

/** Vehicles are asked for within 300 meters, so a location this inaccurate cannot say where. */
private const val MAX_NEARBY_ACCURACY_METERS = 500f

/** Match again once if finishing or a new journey made the matches outdated meanwhile. */
private const val MAX_ANSWER_ATTEMPTS = 2

// These are all outside this package. The journal and the matcher belong to this class alone.
@Suppress("LongParameterList")
internal class DefaultOngoingJourneyRepository @Inject constructor(
    store: OngoingJourneyStore,
    journeys: JourneyRepository,
    private val locations: LocationRepository,
    private val liveVehicles: LiveVehicleRepository,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
    @ApplicationScope applicationScope: CoroutineScope,
) : OngoingJourneyRepository {
    private val journal = OngoingJourneyJournal(store, journeys, clock, diagnostics, dispatcher, applicationScope)
    private val matcher = OngoingJourneyMatcher(journal, diagnostics, dispatcher)
    private val running = Mutex()

    override val state: StateFlow<OngoingJourneyState> = journal.state

    override suspend fun start(): Result<Unit> = try {
        journal.begin()
        Result.success(Unit)
    } catch (failure: SQLException) {
        diagnostics.report(failure)
        Result.failure(failure)
    }

    override suspend fun finish() = journal.finish()

    override suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) {
        repeat(MAX_ANSWER_ATTEMPTS) {
            val snapshot = journal.currentMatches() ?: matcher.match() ?: return
            if (journal.answer(snapshot, rideStartedAtEpochMillis, choice)) return
        }
    }

    override suspend fun dismiss() = journal.dismiss()

    override suspend fun run() = runOnce {
        if (journal.phase is OngoingJourneyPhase.Tracking) track()
        if (journal.phase is OngoingJourneyPhase.Verifying) verifyRides()
    }

    override suspend fun verify() = runOnce {
        if (journal.phase is OngoingJourneyPhase.Verifying) verifyRides()
    }

    private suspend fun runOnce(block: suspend () -> Unit) {
        // Before the lock, so that the state is known even when this returns at once.
        journal.saveWhatIsMissing()
        if (!running.tryLock()) return
        try {
            block()
        } finally {
            running.unlock()
        }
    }

    private suspend fun track() = coroutineScope {
        val positions = MutableSharedFlow<GeoPoint>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        journal.startWatching()?.let(positions::tryEmit)
        val followed = MutableStateFlow(emptySet<LiveVehicleId>())
        val recording = launch {
            locations.observeLocation().collect { location ->
                journal.addLocation(location)
                if (location is LocationState.Fix && location.accuracyMeters <= MAX_NEARBY_ACCURACY_METERS) {
                    positions.emit(location.position)
                }
            }
        }
        watchVehicles(
            positions = positions,
            wanted = followed,
            waitForStep = {
                withTimeoutOrNull(MATCH_INTERVAL_MILLIS) {
                    state.first { it.journeyOrNull?.phase !is OngoingJourneyPhase.Tracking }
                }
            },
            continueAfterStep = {
                if (journal.phase is OngoingJourneyPhase.Tracking) {
                    matcher.match()?.let { snapshot ->
                        followed.value = snapshot.matches.vehiclesToFollow
                        journal.showMatches(snapshot)
                    }
                }
                journal.phase is OngoingJourneyPhase.Tracking
            },
        )
        recording.cancel()
    }

    /** Leaves the phase at [OngoingJourneyPhase.Verifying] while a **Pending Ride** needs the internet. */
    private suspend fun verifyRides() {
        matcher.match()?.vehiclesToLookFor(clock.nowMillis())?.let { lookAgain(it) }
        val snapshot = matcher.match()
        if (snapshot != null) journal.settle(snapshot) else journal.endWithoutMatches()
    }

    /** Where the vehicles are now shows whether the unseen part of a **Pending Ride** is right. */
    private suspend fun lookAgain(wanted: Set<LiveVehicleId>) {
        val position = journal.startWatching() ?: return
        val waitingSince = clock.elapsedMillis()
        watchVehicles(
            positions = flowOf(position),
            wanted = MutableStateFlow(wanted),
            waitForStep = {
                while (journal.isWaitingFor(wanted, waitedMillis = clock.elapsedMillis() - waitingSince)) {
                    delay(CHECK_FEED_MILLIS)
                }
            },
            continueAfterStep = { false },
        )
    }

    /**
     * Records the **Live Vehicles** near [positions] and the [wanted] ones, and saves them after each
     * [waitForStep], until [continueAfterStep] returns false.
     */
    private suspend fun watchVehicles(
        positions: Flow<GeoPoint>,
        wanted: StateFlow<Set<LiveVehicleId>>,
        waitForStep: suspend () -> Unit,
        continueAfterStep: suspend () -> Boolean,
    ) = coroutineScope {
        val recording = launch {
            liveVehicles.observeNearbyVehicles(positions, wanted).collect { journal.addVehicles(it) }
        }
        do {
            waitForStep()
            journal.saveSteps(awaited = wanted.value)
        } while (continueAfterStep())
        recording.cancel()
    }
}
