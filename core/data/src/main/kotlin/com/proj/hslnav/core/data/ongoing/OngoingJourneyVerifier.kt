package com.proj.hslnav.core.data.ongoing

import android.util.Log
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** **Pending Rides** hold back the reveal for at most this long. */
const val MAX_HOLD_MILLIS = 24 * 60 * 60_000L

/** How long to wait for the feed when a finished journey needs it. */
internal const val CONNECT_WAIT_MILLIS = 45_000L
private const val CHECK_FEED_MILLIS = 1_000L

/** Trip details can still be missing for a vehicle the player only just left. */
private const val MISSING_TRIP_MILLIS = 2 * 60_000L

/** Turns a finished **Ongoing Journey** into a **Journey** made of its **Verified Rides**. */
internal class OngoingJourneyVerifier @Inject constructor(
    private val session: OngoingJourneySession,
    private val journeys: JourneyRepository,
    private val liveVehicles: LiveVehicleRepository,
    private val clock: DeviceClock,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    private val diagnostics: Diagnostics,
) {
    // The location layer already drops fake locations where they are not allowed.
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val lastOutcome = AtomicReference<DiagnosticEvent.RidesMatched?>(null)
    private val hasReportedFailure = AtomicBoolean(false)

    /**
     * Matching takes longer the longer the journey is, so new data can still arrive meanwhile.
     * Returns null when there is nothing to match or matching failed.
     */
    suspend fun match(): RideMatches? {
        val snapshot = session.edit { log ->
            Triple(log.id, session.phase?.name ?: "UNKNOWN", log.toRideLog(clock.nowMillis()))
        } ?: return null
        val (journeyId, phaseName, rideLog) = snapshot
        return withContext(dispatcher) {
            val startedAt = System.nanoTime()
            try {
                matcher.match(rideLog).also { matches ->
                    val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                    logOutcome(matches.toDiagnosticEvent(journeyId, phaseName, rideLog, elapsedMs))
                }
            } catch (@Suppress("TooGenericExceptionCaught") failure: RuntimeException) {
                // A bug in matching must not stop the recording. The log can be matched again later.
                Log.e("OngoingJourney", "Matching failed", failure)
                // The same log usually fails again every few seconds.
                if (!hasReportedFailure.getAndSet(true)) diagnostics.report(failure)
                null
            }
        }
    }

    private fun logOutcome(outcome: DiagnosticEvent.RidesMatched) {
        if (!outcome.hasSameOutcomeAs(lastOutcome.getAndSet(outcome))) diagnostics.log(outcome)
    }

    /** Leaves the phase at [OngoingJourneyPhase.VERIFYING] while a **Pending Ride** needs the internet. */
    suspend fun verify() {
        val wanted = match()?.let { vehiclesToLookFor(it) }
        if (wanted != null) lookAgain(wanted)
        val matches = match()
        if (matches == null) {
            // Matching fails for this log every time, and it must not block the next journey forever.
            if (isHoldOver()) {
                session.edit { log ->
                    end(OngoingJourneyOutcome(null, emptyList()))
                    diagnostics.log(DiagnosticEvent.JourneyEnded(log.id, rideCount = 0, stopCount = 0, emptyList()))
                }
            }
            return
        }
        session.edit { publish(matches) }
        val isPending = matches.rides.any { it.status == RideStatus.PENDING }
        if (!isPending || isHoldOver()) acceptRides(matches)
    }

    /**
     * Records an answer for the **Undecided Ride** starting at [rideStartedAtEpochMillis]. If the
     * question is not currently in memory (for example after process death), recomputes matches
     * locally from the **Durable Store** while enforcing the 24-hour hold rule.
     */
    suspend fun answer(rideStartedAtEpochMillis: Long, vehicleId: LiveVehicleId?) {
        val step = when (val initial = tryAnswerInMemory(rideStartedAtEpochMillis, vehicleId)) {
            AnswerStep.NeedsMatch -> {
                val matches = match() ?: return
                answerAfterMatching(matches, rideStartedAtEpochMillis, vehicleId)
            }
            else -> initial
        }
        if (step is AnswerStep.Accept) {
            val matches = step.matches ?: match() ?: return
            acceptRides(matches)
        }
    }

    private suspend fun answerAfterMatching(
        matches: RideMatches,
        rideStartedAtEpochMillis: Long,
        vehicleId: LiveVehicleId?,
    ): AnswerStep = session.edit { log ->
        when (session.phase) {
            null, OngoingJourneyPhase.ENDED -> AnswerStep.Done
            OngoingJourneyPhase.TRACKING -> {
                val question = matches.withAnswers(log.answers).rides.questions()
                    .firstOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
                if (question != null) recordAnswer(log, question, vehicleId, diagnostics)
                publish(matches)
                AnswerStep.Done
            }
            OngoingJourneyPhase.VERIFYING, OngoingJourneyPhase.ASKING ->
                answerWhileFinishing(log, matches, rideStartedAtEpochMillis, vehicleId, clock.nowMillis(), diagnostics)
        }
    } ?: AnswerStep.Done

    private suspend fun tryAnswerInMemory(
        rideStartedAtEpochMillis: Long,
        vehicleId: LiveVehicleId?,
    ): AnswerStep = session.edit { log ->
        val phase = session.phase
        val question = session.state.value.journeyOrNull?.questions
            ?.firstOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
        when {
            phase == null || phase == OngoingJourneyPhase.ENDED -> AnswerStep.Done
            question == null -> AnswerStep.NeedsMatch
            else -> {
                val answer = recordAnswer(log, question, vehicleId, diagnostics)
                update { journey ->
                    // The earlier answers are already in these rides, and their ride may be gone by now.
                    val answered = RideMatches(journey.rides, journey.rejected, vehiclesToFollow = emptySet())
                        .withAnswers(listOf(answer))
                    // Found again, because a new match can have changed this one since the player saw it.
                    journey.withRides(answered).copy(questions = answered.rides.questions())
                }
                val isLast = phase == OngoingJourneyPhase.ASKING &&
                    session.state.value.journeyOrNull?.questions.isNullOrEmpty()
                // If accepting fails now, it is tried again like any other unverified journey.
                if (isLast) {
                    update { it.copy(phase = OngoingJourneyPhase.VERIFYING) }
                    AnswerStep.Accept(matches = null)
                } else {
                    AnswerStep.Done
                }
            }
        }
    } ?: AnswerStep.Done

    private suspend fun acceptRides(matches: RideMatches) = session.edit { log ->
        if (session.phase == OngoingJourneyPhase.ENDED) return@edit
        val answered = matches.withAnswers(log.answers)
        val questions = answered.rides.filter { it.status == RideStatus.VERIFIED }.questions()
        if (questions.isNotEmpty() && !log.isHoldOver(clock.nowMillis())) {
            update { it.copy(phase = OngoingJourneyPhase.ASKING, questions = questions) }
            diagnostics.log(DiagnosticEvent.QuestionsAsked(log.id, questions.size))
            return@edit
        }
        val settled = answered.withoutQuestions()
        val journey = log.toAcceptedJourney(settled.rides, clock.nowMillis())
        // Already there when the app was closed between saving it and saving the outcome.
        val isSaved = journey == null ||
            journeys.getJourneyById(journey.id) != null ||
            journeys.saveAcceptedJourney(journey).onFailure(diagnostics::report).isSuccess
        val rejected = settled.rejected +
            settled.rides.filter { it.status == RideStatus.PENDING }.map(MatchedRide::asUnconfirmed)
        if (isSaved) {
            end(OngoingJourneyOutcome(journey?.id, rejected))
            diagnostics.log(
                DiagnosticEvent.JourneyEnded(
                    journeyId = log.id,
                    rideCount = journey?.rides?.size ?: 0,
                    stopCount = journey?.visitedStops?.size ?: 0,
                    rejected = rejected.map { it.reason.name },
                ),
            )
        }
    }

    private suspend fun isHoldOver(): Boolean = session.edit { log -> log.isHoldOver(clock.nowMillis()) } == true

    /** Null when seeing vehicles again cannot change the result. */
    private suspend fun vehiclesToLookFor(matches: RideMatches): Set<LiveVehicleId>? = session.edit { log ->
        val withoutTrip = matches.rejected.filter {
            it.reason == RideRejectionReason.TRIP_UNKNOWN &&
                clock.nowMillis() - it.endedAtEpochMillis <= MISSING_TRIP_MILLIS
        }
        val isPending = matches.rides.any { it.status == RideStatus.PENDING }
        (matches.vehiclesToFollow + withoutTrip.mapNotNull { it.vehicle?.id })
            .takeIf { isPending || withoutTrip.isNotEmpty() || log.isOffline }
    }

    /** Where the vehicles are now shows whether the unseen part of a **Pending Ride** is right. */
    private suspend fun lookAgain(wanted: Set<LiveVehicleId>) = coroutineScope {
        val monitor = session.edit { log -> FeedMonitor(log, clock.nowMillis()) }
        val position = session.edit { log -> log.lastFix?.position }
        if (monitor == null || position == null) return@coroutineScope
        launch {
            liveVehicles.observeNearbyVehicles(flowOf(position), flowOf(wanted))
                .collect { session.onVehicles(it, monitor, clock) }
        }
        val waitingSince = clock.elapsedMillis()
        while (true) {
            val keepWaiting = session.edit {
                val maxWait = if (monitor.isConnected) CONNECT_WAIT_MILLIS + LOOK_AGAIN_MILLIS else CONNECT_WAIT_MILLIS
                !monitor.hasLookedAgain(wanted, clock.nowMillis()) && clock.elapsedMillis() - waitingSince < maxWait
            } == true
            if (!keepWaiting) break
            delay(CHECK_FEED_MILLIS)
        }
        session.edit { log ->
            saver.flush(log.id)
            if (log.isOffline) {
                monitor.update(wanted, clock.nowMillis())
                saver.saveOfflinePeriods(log)
                showConnection(log.isOffline && !monitor.isConnected, diagnostics)
            }
        }
        coroutineContext.cancelChildren()
    }
}

private sealed interface AnswerStep {
    data object Done : AnswerStep

    data object NeedsMatch : AnswerStep

    data class Accept(val matches: RideMatches?) : AnswerStep
}

private fun OngoingJourneyLog.isHoldOver(nowMillis: Long): Boolean =
    nowMillis - (finishedAtEpochMillis ?: nowMillis) >= MAX_HOLD_MILLIS

private suspend fun OngoingJourneySession.Editor.answerWhileFinishing(
    log: OngoingJourneyLog,
    matches: RideMatches,
    rideStartedAtEpochMillis: Long,
    vehicleId: LiveVehicleId?,
    nowMillis: Long,
    diagnostics: Diagnostics,
): AnswerStep {
    val isPending = matches.rides.any { it.status == RideStatus.PENDING }
    val holdOver = log.isHoldOver(nowMillis)
    val verifiedQuestions = matches.withAnswers(log.answers).rides
        .filter { it.status == RideStatus.VERIFIED }
        .questions()
    val question = verifiedQuestions.firstOrNull { it.rideStartedAtEpochMillis == rideStartedAtEpochMillis }
    return when {
        isPending || holdOver -> {
            publish(matches)
            if (holdOver) AnswerStep.Accept(matches) else AnswerStep.Done
        }
        question == null -> {
            publish(matches)
            if (verifiedQuestions.isNotEmpty()) {
                update { it.copy(phase = OngoingJourneyPhase.ASKING, questions = verifiedQuestions) }
                AnswerStep.Done
            } else {
                AnswerStep.Accept(matches)
            }
        }
        else -> {
            recordAnswer(log, question, vehicleId, diagnostics)
            val afterAnswer = matches.withAnswers(log.answers)
            val remaining = afterAnswer.rides.filter { it.status == RideStatus.VERIFIED }.questions()
            update {
                it.withRides(afterAnswer).copy(
                    phase = if (remaining.isEmpty()) OngoingJourneyPhase.VERIFYING else OngoingJourneyPhase.ASKING,
                    questions = remaining,
                    path = log.toPath(afterAnswer.rides),
                )
            }
            if (remaining.isEmpty()) AnswerStep.Accept(matches) else AnswerStep.Done
        }
    }
}

private suspend fun OngoingJourneySession.Editor.recordAnswer(
    log: OngoingJourneyLog,
    question: VehicleQuestion,
    vehicleId: LiveVehicleId?,
    diagnostics: Diagnostics,
): VehicleAnswer {
    val answer = VehicleAnswer(question, vehicleId)
    log.answers += answer
    saver.saveAnswer(log.id, answer)
    diagnostics.log(DiagnosticEvent.QuestionAnswered(log.id, isSure = vehicleId != null))
    return answer
}

/** Says how matching went, but not which vehicles, routes or stops were involved. */
internal fun RideMatches.toDiagnosticEvent(journeyId: String, phase: String, log: RideLog, durationMillis: Long) =
    DiagnosticEvent.RidesMatched(
        journeyId = journeyId,
        phase = phase,
        rides = rides.map { it.status.name },
        modes = rides.mapNotNull { it.options.first().vehicle?.mode?.name },
        undecidedCount = rides.count(MatchedRide::needsAnswer),
        rejected = rejected.map { it.reason.name },
        locationCount = log.fixes.size,
        vehiclePositionCount = log.vehicleSightings.size,
        durationMillis = durationMillis,
    )

/** The 24 hours are over and its offline parts were never checked. */
private fun MatchedRide.asUnconfirmed() = options.first().let { ride ->
    RejectedRide(
        vehicle = ride.vehicle,
        reason = RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED,
        startedAtEpochMillis = ride.boardingStop.visitedAtEpochMillis,
        endedAtEpochMillis = ride.exitStop.visitedAtEpochMillis,
    )
}
