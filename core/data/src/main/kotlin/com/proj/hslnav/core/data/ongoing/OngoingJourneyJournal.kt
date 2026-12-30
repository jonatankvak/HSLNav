package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import android.util.Log
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import java.util.UUID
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

/** **Pending Rides** hold back the reveal for at most this long. */
const val MAX_HOLD_MILLIS = 24 * 60 * 60_000L

/**
 * Keeps the one **Ongoing Journey**: what was recorded, its copy in the **Durable Store**, and the
 * [state] the player sees.
 *
 * Every change goes through a function here, which keeps all three together. Only locations and vehicles
 * wait for the next [saveSteps]. Changes from the screen, the location stream and the feed never overlap,
 * and leaving the screen does not stop one halfway.
 */
// Each function needs the same lock, and splitting them would let others change the record without it.
@Suppress("TooManyFunctions")
internal class OngoingJourneyJournal(
    private val store: OngoingJourneyStore,
    private val journeys: JourneyRepository,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    private val dispatcher: CoroutineDispatcher,
    applicationScope: CoroutineScope,
) {
    private val _state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)

    /** The first collection reads the saved journey, if nothing else has done so yet. */
    val state: StateFlow<OngoingJourneyState> = _state.asStateFlow()

    val phase: OngoingJourneyPhase? get() = _state.value.journeyOrNull?.phase

    private val lock = Mutex()
    private var record: OngoingJourneyRecord? = null

    /** Dismissed, but still in the **Durable Store** because deleting it failed. */
    private var undeleted: OngoingJourneyRecord? = null
    private var feed: FeedMonitor? = null
    private var latestMatches: MatchedSnapshot? = null
    private var lastLocationQuality: DiagnosticEvent.LocationQuality? = null

    init {
        applicationScope.launch {
            _state.subscriptionCount.first { it > 0 }
            ensureLoaded()
        }
    }

    /** Reads the saved journey once if it has not been loaded yet. */
    private suspend fun ensureLoaded() = onceLoaded { }

    /**
     * Tries again what failed before, for example because the phone was full. Once the journey has ended,
     * nothing else does. Also loads the saved journey if that has not been done yet.
     */
    suspend fun saveWhatIsMissing() = onceLoaded {
        record?.save()
        if (undeleted?.delete() == true) undeleted = null
    }

    /** Begins a new journey unless one is not over yet. Fails when it cannot be saved. */
    suspend fun begin() = onceLoaded {
        if (phase != null && phase !is OngoingJourneyPhase.Ended) return@onceLoaded
        val new = OngoingJourneyRecord.create(store, UUID.randomUUID().toString(), clock.nowMillis())
        open(new)
        diagnostics.log(DiagnosticEvent.JourneyStarted(new.id))
    }

    /**
     * Call this before recording from a newly opened feed, so that the time since the last recorded step
     * counts as offline. Returns the last known position.
     */
    suspend fun startWatching(): GeoPoint? = change { record ->
        feed = FeedMonitor(record, clock.nowMillis())
        record.lastFix?.position
    }

    suspend fun addLocation(location: LocationState) {
        change { record ->
            if (location is LocationState.Fix) {
                record.addFix(PlayerFix(location.position, location.accuracyMeters, location.timestampMillis))
            }
            val quality = location.toQuality(record.id)
            if (quality != lastLocationQuality) {
                lastLocationQuality = quality
                diagnostics.log(quality)
            }
            // The path follows a new location at once, without waiting for the next match. After Finish, none is added.
            val isTracking = phase is OngoingJourneyPhase.Tracking
            update {
                it.copy(
                    location = location.toStatus(),
                    path = if (isTracking) record.pathWith(record.currentAnswered()) else it.path,
                )
            }
        }
    }

    suspend fun addVehicles(vehicles: LiveVehicles) {
        change { record ->
            record.addSightings(vehicles.vehicles, clock.nowMillis())
            feed?.onConnection(vehicles.isConnected, clock.nowMillis())
            update { journey ->
                journey.copy(currentVehicle = journey.currentVehicle?.let { record.lastSighting(it.id) })
            }
        }
    }

    /**
     * Saves what was recorded since the last time, and whether the feed was offline meanwhile. An
     * offline period only ends once the [awaited] vehicles were looked for.
     */
    suspend fun saveSteps(awaited: Set<LiveVehicleId>) {
        change { record ->
            val monitor = feed ?: return@change
            record.replaceOfflinePeriods(monitor.updatedOfflinePeriods(awaited, clock.nowMillis()))
            record.save()
            val isOffline = record.isOffline && !monitor.isConnected
            update {
                if (it.isOffline != isOffline) diagnostics.log(DiagnosticEvent.JourneyConnection(it.id, isOffline))
                it.copy(isOffline = isOffline)
            }
        }
    }

    /** True while the [awaited] vehicles may still appear in the feed. */
    suspend fun isWaitingFor(awaited: Set<LiveVehicleId>, waitedMillis: Long): Boolean =
        change { feed?.isWaitingFor(awaited, waitedMillis, clock.nowMillis()) } == true

    /** A copy of everything recorded so far, or null when there is no **Ongoing Journey**. */
    suspend fun recorded(): RecordedJourney? = change { record ->
        phase?.let { RecordedJourney(record.id, it, record.toRideLog(clock.nowMillis())) }
    }

    /** The matches shown last, or null when the journey has changed too much since. */
    suspend fun currentMatches(): MatchedSnapshot? = change { record ->
        latestMatches?.takeIf { it.isCurrentFor(record) }
    }

    /** Shows the matches while tracking, and finishes a journey that is over by itself. */
    suspend fun showMatches(snapshot: MatchedSnapshot) {
        change { record ->
            if (phase !is OngoingJourneyPhase.Tracking || !snapshot.isCurrentFor(record)) return@change
            val matches = snapshot.matches
            val now = clock.nowMillis()
            val needed = matches.vehiclesToFollow +
                matches.rides.flatMap { ride -> ride.options.mapNotNull { it.vehicle?.id } } +
                matches.rejected.mapNotNull { it.vehicle?.id }
            record.forgetVehicles(needed, now)
            record.publish(snapshot)
            if (record.toRideLog(now).endsByItself(matches, record.startedAtEpochMillis)) {
                val endAt = matches.rides.maxOfOrNull { it.endedAtEpochMillis } ?: now
                record.finishTracking(endAt, isAutomatic = true)
            }
        }
    }

    /** Does nothing when tracking is already over, for example after a second tap on Finish. */
    suspend fun finish() {
        change { record ->
            if (phase is OngoingJourneyPhase.Tracking) record.finishTracking(clock.nowMillis(), isAutomatic = false)
        }
    }

    /**
     * Records an answer for the **Undecided Ride** starting near [rideStartedAtEpochMillis], and accepts
     * the journey when that was all it waited for. Answers after the 24-hour hold no longer count.
     *
     * Returns false when [snapshot] is outdated and the journey has to be matched again first.
     */
    suspend fun answer(snapshot: MatchedSnapshot, rideStartedAtEpochMillis: Long, choice: VehicleChoice): Boolean =
        change { record ->
            if (phase is OngoingJourneyPhase.Ended) return@change true
            if (!snapshot.isCurrentFor(record)) return@change false
            val isHoldOver = record.isHoldOver()
            val answer = if (isHoldOver) {
                null
            } else {
                record.undecidedIn(snapshot).answerFor(rideStartedAtEpochMillis, choice)
            }
            if (answer != null) {
                record.addAnswer(answer)
                diagnostics.log(DiagnosticEvent.QuestionAnswered(record.id, isSure = choice != VehicleChoice.NotSure))
            }
            // Before publishing, because without open questions the journey no longer waits for an answer.
            val wasWaitingForAnswer = answer != null || phase is OngoingJourneyPhase.Asking
            record.publish(snapshot)
            val canBeAccepted = snapshot.isFinished && !snapshot.hasPendingRide
            if (isHoldOver || (canBeAccepted && wasWaitingForAnswer)) record.accept(snapshot)
            true
        } ?: true

    /** Shows the matches of a finished journey, and accepts them unless a **Pending Ride** holds them back. */
    suspend fun settle(snapshot: MatchedSnapshot) {
        // The player can dismiss the finished journey and start the next one before it was matched again.
        if (!snapshot.isFinished) return
        change { record ->
            if (phase is OngoingJourneyPhase.Ended || !snapshot.isCurrentFor(record)) return@change
            record.publish(snapshot)
            if (!snapshot.hasPendingRide || record.isHoldOver()) record.accept(snapshot)
        }
    }

    /** For a journey that cannot be matched. It must not block the next one forever. */
    suspend fun endWithoutMatches() {
        change { record ->
            val settling = phase as? OngoingJourneyPhase.Settling ?: return@change
            if (record.isHoldOver()) record.conclude(settling, journey = null, emptyList())
        }
    }

    /** Deletes the journey once it has ended. */
    suspend fun dismiss() {
        change { record ->
            if (phase is OngoingJourneyPhase.Ended) {
                if (!record.delete()) undeleted = record
                open(null)
            }
        }
    }

    private fun open(opened: OngoingJourneyRecord?) {
        record = opened
        feed = null
        latestMatches = null
        _state.value = opened?.let { OngoingJourneyState.Active(it.toOngoingJourney()) } ?: OngoingJourneyState.None
    }

    /** Runs [block] with the current record, or returns null when there is no **Ongoing Journey**. */
    private suspend fun <T> change(block: suspend (OngoingJourneyRecord) -> T): T? = onceLoaded {
        record?.let { block(it) }
    }

    /** The work grows with the length of the journey, so it never runs on the caller's thread. */
    private suspend fun <T> onceLoaded(block: suspend () -> T): T = withContext(NonCancellable + dispatcher) {
        lock.withLock {
            if (_state.value == OngoingJourneyState.Loading) open(loadSaved())
            block()
        }
    }

    private suspend fun loadSaved(): OngoingJourneyRecord? = try {
        OngoingJourneyRecord.load(store)
    } catch (failure: SQLException) {
        Log.e("OngoingJourney", "The saved journey cannot be read", failure)
        null
    }

    private fun update(change: (OngoingJourney) -> OngoingJourney) {
        val journey = _state.value.journeyOrNull ?: return
        _state.value = OngoingJourneyState.Active(change(journey))
    }

    private fun OngoingJourneyRecord.publish(snapshot: MatchedSnapshot) {
        latestMatches = snapshot
        val undecided = undecidedIn(snapshot)
        update {
            it.withRides(undecided.answered, record = this).copy(phase = it.phase.withQuestions(undecided.questions))
        }
    }

    /** The vehicle always belongs to the rides, so that an answer shows at once. */
    private fun OngoingJourney.withRides(answered: RideMatches, record: OngoingJourneyRecord): OngoingJourney {
        val vehicle = answered.rides.lastOrNull { it.status == RideStatus.ONGOING }?.options?.first()?.vehicle
        return copy(
            rides = answered.rides,
            currentVehicle = vehicle?.let { record.lastSighting(it.id) },
            path = record.pathWith(answered),
        )
    }

    private suspend fun OngoingJourneyRecord.finishTracking(atMillis: Long, isAutomatic: Boolean) {
        val tracking = phase as? OngoingJourneyPhase.Tracking ?: return
        val answered = currentAnswered()
        latestMatches = null
        finish(atMillis)
        update {
            it.copy(
                phase = OngoingJourneyPhase.Verifying(atMillis, tracking.questions),
                currentVehicle = null,
                path = pathWith(answered),
            )
        }
        diagnostics.log(DiagnosticEvent.JourneyFinished(id, isAutomatic))
    }

    /** Asks the open questions first, and otherwise turns the **Verified Rides** into a **Journey**. */
    private suspend fun OngoingJourneyRecord.accept(snapshot: MatchedSnapshot) {
        val settling = phase as? OngoingJourneyPhase.Settling ?: return
        val undecided = undecidedIn(snapshot)
        val questions = undecided.questions
        if (questions.isNotEmpty() && !isHoldOver()) {
            update { it.withRides(undecided.answered, record = this).copy(phase = settling.asking(questions)) }
            if (settling !is OngoingJourneyPhase.Asking) {
                diagnostics.log(DiagnosticEvent.QuestionsAsked(id, questions.size))
            }
            return
        }
        // If accepting fails below, the journey stays in Verifying so it is tried again later.
        if (settling is OngoingJourneyPhase.Asking) {
            update { it.copy(phase = OngoingJourneyPhase.Verifying(settling.finishedAtEpochMillis)) }
        }
        val settled = undecided.settled()
        val journey = toAcceptedJourney(settled, clock.nowMillis())
        // Already there when the app was closed between saving it and saving the outcome.
        val isSaved = journey == null ||
            journeys.getJourneyById(journey.id) != null ||
            journeys.saveAcceptedJourney(journey).onFailure(diagnostics::report).isSuccess
        val unconfirmed = settled.rides.filter { it.status == RideStatus.PENDING }.map(MatchedRide::asUnconfirmed)
        if (isSaved) conclude(settling, journey, settled.rejected + unconfirmed)
    }

    private suspend fun OngoingJourneyRecord.conclude(
        settling: OngoingJourneyPhase.Settling,
        journey: Journey?,
        rejected: List<RejectedRide>,
    ) {
        latestMatches = null
        val outcome = OngoingJourneyOutcome(journey?.id, rejected)
        end(outcome)
        update { it.copy(phase = outcome.toEndedPhase(settling.finishedAtEpochMillis)) }
        diagnostics.log(
            DiagnosticEvent.JourneyEnded(
                journeyId = id,
                rideCount = journey?.rides?.size ?: 0,
                stopCount = journey?.visitedStops?.size ?: 0,
                rejected = rejected.map { it.reason.name },
            ),
        )
    }

    private fun OngoingJourneyRecord.isHoldOver(): Boolean {
        val now = clock.nowMillis()
        return now - (finishedAtEpochMillis ?: now) >= MAX_HOLD_MILLIS
    }

    /** The matches shown last with the answers, or null when the journey has changed too much since. */
    private fun OngoingJourneyRecord.currentAnswered(): RideMatches? =
        latestMatches?.takeIf { it.isCurrentFor(this) }?.let { undecidedIn(it).answered }

    private fun OngoingJourneyRecord.pathWith(matches: RideMatches?) =
        toRideLog(clock.nowMillis()).toPath(matches, untilMillis = finishedAtEpochMillis ?: Long.MAX_VALUE)

    private fun OngoingJourneyRecord.toOngoingJourney() = OngoingJourney(
        id = id,
        startedAtEpochMillis = startedAtEpochMillis,
        phase = toPhase(),
        path = pathWith(matches = null),
    )
}

private fun OngoingJourneyRecord.toPhase(): OngoingJourneyPhase {
    val finishedAt = finishedAtEpochMillis ?: return OngoingJourneyPhase.Tracking()
    return outcome?.toEndedPhase(finishedAt) ?: OngoingJourneyPhase.Verifying(finishedAt)
}

private fun OngoingJourneyOutcome.toEndedPhase(finishedAtEpochMillis: Long): OngoingJourneyPhase.Ended {
    val journeyId = acceptedJourneyId
    return if (journeyId != null) {
        OngoingJourneyPhase.Ended.Accepted(finishedAtEpochMillis, journeyId, rejected)
    } else {
        OngoingJourneyPhase.Ended.NothingVerified(finishedAtEpochMillis, rejected)
    }
}

/** What there is to match, copied so that recording can go on meanwhile. */
internal data class RecordedJourney(val id: String, val phase: OngoingJourneyPhase, val rideLog: RideLog)

/** Matches tied to the journey identity and finish status they were computed from. */
internal data class MatchedSnapshot(
    val journeyId: String,
    val isFinished: Boolean,
    val isOffline: Boolean,
    val matches: RideMatches,
) {
    val hasPendingRide: Boolean get() = matches.rides.any { it.status == RideStatus.PENDING }

    fun isCurrentFor(record: OngoingJourneyRecord): Boolean =
        record.id == journeyId && (record.finishedAtEpochMillis != null) == isFinished
}

private fun OngoingJourneyRecord.undecidedIn(snapshot: MatchedSnapshot) = UndecidedRides(snapshot.matches, answers)

/** The 24 hours are over and its offline parts were never checked. */
private fun MatchedRide.asUnconfirmed() = options.first().let { ride ->
    RejectedRide(
        vehicle = ride.vehicle,
        reason = RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED,
        startedAtEpochMillis = ride.boardingStop.visitedAtEpochMillis,
        endedAtEpochMillis = ride.exitStop.visitedAtEpochMillis,
    )
}
