package com.helstop.core.data.ongoing

import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.common.diagnostics.Diagnostics
import com.helstop.core.data.DeviceClock
import com.helstop.core.data.rides.RideMatches
import com.helstop.core.database.journey.JourneyDurableStore
import com.helstop.core.location.LocationState
import com.helstop.core.model.Journey
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.LiveVehicles
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.OngoingJourneyOutcome
import com.helstop.core.model.PlayerFix
import com.helstop.core.model.RejectedRide
import com.helstop.core.model.RideRejectionReason
import com.helstop.core.model.RideStatus
import kotlinx.coroutines.CancellationException

/** **Pending Rides** hold back the reveal for at most this long. */
const val MAX_HOLD_MILLIS = 24 * 60 * 60_000L

/** Trip details can still be missing for a vehicle the player only just left. */
private const val MISSING_TRIP_MILLIS = 2 * 60_000L

/**
 * One **Ongoing Journey** in the [OngoingJourneyJournal]: its [record], what the player sees of it, and the
 * steps from tracking to its end. Every change keeps them together. Not thread-safe, so only the journal
 * uses it.
 *
 * @param show called with every change of [journey], also in the middle of a longer step.
 */
internal class JournalEntry(
    val record: OngoingJourneyRecord,
    private val journeys: JourneyDurableStore,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    private val show: (OngoingJourney) -> Unit,
) {
    var journey: OngoingJourney = OngoingJourney(
        id = record.id,
        startedAtEpochMillis = record.startedAtEpochMillis,
        phase = record.toPhase(),
        path = record.pathWith(matches = null, clock.nowMillis()),
    )
        private set(value) {
            field = value
            show(value)
        }

    val phase: OngoingJourneyPhase get() = journey.phase

    /** The matches shown last, or null when the journey has changed too much since. */
    var latestMatches: MatchedSnapshot? = null
        private set
    private var lastLocationQuality: DiagnosticEvent.LocationQuality? = null

    /** The matches shown last with the answers. */
    private val latestAnswered: RideMatches? get() = latestMatches?.let { record.undecidedIn(it).answered }

    private val isHoldOver: Boolean
        get() {
            val now = clock.nowMillis()
            return now - (record.finishedAtEpochMillis ?: now) >= MAX_HOLD_MILLIS
        }

    fun addLocation(location: LocationState) {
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
        journey = journey.copy(
            location = location.toStatus(),
            path = if (isTracking) record.pathWith(latestAnswered, clock.nowMillis()) else journey.path,
        )
    }

    fun addVehicles(vehicles: LiveVehicles) {
        record.addVehicles(vehicles, clock.nowMillis())
        journey = journey.copy(currentVehicle = journey.currentVehicle?.let { record.lastSightings[it.id] })
    }

    /** Saves what was recorded since the last time, see [OngoingJourneyRecord.saveSteps]. */
    suspend fun saveSteps(awaited: Set<LiveVehicleId>) {
        record.saveSteps(awaited, clock.nowMillis())
        val isOffline = record.isOffline
        if (journey.isOffline != isOffline) diagnostics.log(DiagnosticEvent.JourneyConnection(record.id, isOffline))
        journey = journey.copy(isOffline = isOffline)
    }

    /** What there is to match, or null when the journey is over. */
    fun copyToMatch(): RecordedJourney? = phase.takeIf { it !is OngoingJourneyPhase.Ended }?.let {
        RecordedJourney(record.id, it, record.toRideLog(clock.nowMillis()))
    }

    /** Shows the matches while tracking, and finishes a journey that is over by itself. */
    suspend fun showMatches(snapshot: MatchedSnapshot) {
        if (phase !is OngoingJourneyPhase.Tracking || !snapshot.isCurrentFor(record)) return
        val matches = snapshot.matches
        val now = clock.nowMillis()
        val needed = matches.vehiclesToFollow +
            matches.rides.flatMap { ride -> ride.options.mapNotNull { it.vehicle?.id } } +
            matches.rejected.mapNotNull { it.vehicle?.id }
        record.forgetVehicles(needed, now)
        publish(snapshot)
        if (record.toRideLog(now).endsByItself(matches, record.startedAtEpochMillis)) {
            val endAt = matches.rides.maxOfOrNull { it.endedAtEpochMillis } ?: now
            finish(endAt, isAutomatic = true)
        }
    }

    /** Does nothing when tracking is already over, for example after a second tap on Finish. */
    suspend fun finish(atMillis: Long, isAutomatic: Boolean) {
        val tracking = phase as? OngoingJourneyPhase.Tracking ?: return
        val answered = latestAnswered
        latestMatches = null
        record.finish(atMillis)
        journey = journey.copy(
            phase = OngoingJourneyPhase.Verifying(atMillis, tracking.questions),
            currentVehicle = null,
            hasLeftVehicle = false,
            path = record.pathWith(answered, clock.nowMillis()),
        )
        diagnostics.log(DiagnosticEvent.JourneyFinished(record.id, isAutomatic))
    }

    /**
     * Records an answer for the **Undecided Ride** starting near [rideStartedAtEpochMillis], and accepts
     * the journey when that was all it waited for. Answers after the 24-hour hold no longer count.
     *
     * Returns false when [snapshot] is outdated and the journey has to be matched again first.
     */
    suspend fun answer(snapshot: MatchedSnapshot, rideStartedAtEpochMillis: Long, choice: VehicleChoice): Boolean {
        val isOver = phase is OngoingJourneyPhase.Ended
        if (isOver || !snapshot.isCurrentFor(record)) return isOver
        val isHoldOver = isHoldOver
        val answer = if (isHoldOver) null else record.undecidedIn(snapshot).answerFor(rideStartedAtEpochMillis, choice)
        if (answer != null) {
            record.addAnswer(answer)
            diagnostics.log(DiagnosticEvent.QuestionAnswered(record.id, isSure = choice != VehicleChoice.NotSure))
        }
        // Before publishing, because without open questions the journey no longer waits for an answer.
        val wasWaitingForAnswer = answer != null || phase is OngoingJourneyPhase.Asking
        publish(snapshot)
        val canBeAccepted = snapshot.isFinished && !snapshot.hasPendingRide
        if (isHoldOver || (canBeAccepted && wasWaitingForAnswer)) accept(snapshot)
        return true
    }

    /**
     * Shows the matches of a finished journey, and accepts them unless a **Pending Ride** holds them back.
     *
     * @param snapshot null when the journey cannot be matched. It must not block the next one forever.
     */
    suspend fun settle(snapshot: MatchedSnapshot?) {
        val settling = phase as? OngoingJourneyPhase.Settling ?: return
        if (snapshot == null) {
            if (isHoldOver) conclude(settling, journey = null, emptyList())
        } else if (snapshot.isCurrentFor(record)) {
            publish(snapshot)
            if (!snapshot.hasPendingRide || isHoldOver) accept(snapshot)
        }
    }

    private fun publish(snapshot: MatchedSnapshot) {
        latestMatches = snapshot
        val undecided = record.undecidedIn(snapshot)
        journey = journey.withRides(undecided.answered, record, clock.nowMillis())
            .copy(phase = phase.withQuestions(undecided.questions))
    }

    /** Asks the open questions first, and otherwise turns the **Verified Rides** into a **Journey**. */
    private suspend fun accept(snapshot: MatchedSnapshot) {
        val settling = phase as? OngoingJourneyPhase.Settling ?: return
        val undecided = record.undecidedIn(snapshot)
        val questions = undecided.questions
        if (questions.isNotEmpty() && !isHoldOver) {
            journey = journey.withRides(undecided.answered, record, clock.nowMillis())
                .copy(phase = settling.asking(questions))
            if (settling !is OngoingJourneyPhase.Asking) {
                diagnostics.log(DiagnosticEvent.QuestionsAsked(record.id, questions.size))
            }
            return
        }
        // If accepting fails below, the journey stays in Verifying so it is tried again later.
        if (settling is OngoingJourneyPhase.Asking) {
            journey = journey.copy(phase = OngoingJourneyPhase.Verifying(settling.finishedAtEpochMillis))
        }
        val settled = undecided.settled()
        val accepted = record.toAcceptedJourney(settled, clock.nowMillis())
        // Already there when the app was closed between saving it and saving the outcome.
        val isSaved = accepted == null ||
            journeys.getJourneyById(accepted.id) != null ||
            journeys.trySaving(accepted, diagnostics)
        val unconfirmed = settled.rides.filter { it.status == RideStatus.PENDING }.map(MatchedRide::asUnconfirmed)
        if (isSaved) conclude(settling, accepted, settled.rejected + unconfirmed)
    }

    private suspend fun conclude(
        settling: OngoingJourneyPhase.Settling,
        journey: Journey?,
        rejected: List<RejectedRide>,
    ) {
        latestMatches = null
        val outcome = OngoingJourneyOutcome(journey?.id, rejected)
        record.finish(settling.finishedAtEpochMillis, outcome)
        this.journey = this.journey.copy(phase = outcome.toEndedPhase(settling.finishedAtEpochMillis))
        diagnostics.log(
            DiagnosticEvent.JourneyEnded(
                journeyId = record.id,
                rideCount = journey?.rides?.size ?: 0,
                stopCount = journey?.visitedStops?.size ?: 0,
                rejected = rejected.map { it.reason.name },
            ),
        )
    }
}

// Whatever the reason, the journey stays in Verifying and saving it is tried again later.
@Suppress("TooGenericExceptionCaught")
private suspend fun JourneyDurableStore.trySaving(journey: Journey, diagnostics: Diagnostics): Boolean = try {
    saveAcceptedJourney(journey)
    true
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    diagnostics.report(failure)
    false
}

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

    /** Null when seeing vehicles again cannot change the result of a finished journey. */
    fun vehiclesToLookFor(nowMillis: Long): Set<LiveVehicleId>? {
        val withoutTrip = matches.rejected.filter {
            it.reason == RideRejectionReason.TRIP_UNKNOWN && nowMillis - it.endedAtEpochMillis <= MISSING_TRIP_MILLIS
        }
        return (matches.vehiclesToFollow + withoutTrip.mapNotNull { it.vehicle?.id })
            .takeIf { hasPendingRide || withoutTrip.isNotEmpty() || isOffline }
    }
}

private fun OngoingJourneyRecord.undecidedIn(snapshot: MatchedSnapshot) = UndecidedRides(snapshot.matches, answers)

private fun OngoingJourneyRecord.pathWith(matches: RideMatches?, nowMillis: Long) =
    toRideLog(nowMillis).toPath(matches, untilMillis = finishedAtEpochMillis ?: Long.MAX_VALUE)

/** The vehicle always belongs to the rides, so that an answer shows at once. */
private fun OngoingJourney.withRides(
    answered: RideMatches,
    record: OngoingJourneyRecord,
    nowMillis: Long,
): OngoingJourney {
    val vehicle = answered.rides.lastOrNull { it.status == RideStatus.ONGOING }?.options?.first()?.vehicle
    return copy(
        rides = answered.rides,
        currentVehicle = vehicle?.let { record.lastSightings[it.id] },
        hasLeftVehicle = vehicle?.let { answered.ongoingVehicles[it.id]?.leftAtEpochMillis } != null,
        path = record.pathWith(answered, nowMillis),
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

/** The 24 hours are over and its offline parts were never checked. */
private fun MatchedRide.asUnconfirmed() = options.first().let { ride ->
    RejectedRide(
        vehicle = ride.vehicle,
        reason = RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED,
        startedAtEpochMillis = ride.boardingStop.visitedAtEpochMillis,
        endedAtEpochMillis = ride.exitStop.visitedAtEpochMillis,
    )
}
