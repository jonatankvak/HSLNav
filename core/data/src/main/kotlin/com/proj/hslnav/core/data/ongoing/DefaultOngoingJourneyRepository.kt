package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

internal class DefaultOngoingJourneyRepository @Inject constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
) : OngoingJourneyRepository {
    override val state: StateFlow<OngoingJourneyState> = session.state

    override suspend fun start(): Result<Unit> = try {
        val id = UUID.randomUUID().toString()
        session.begin(OngoingJourneyLog(id = id, startedAtEpochMillis = clock.nowMillis()))
        diagnostics.log(DiagnosticEvent.JourneyStarted(state.value.journeyOrNull?.id ?: id))
        Result.success(Unit)
    } catch (failure: SQLException) {
        diagnostics.report(failure)
        Result.failure(failure)
    }

    override suspend fun finish() {
        session.edit { log ->
            diagnostics.log(DiagnosticEvent.JourneyFinished(log.id, isAutomatic = false))
            finishTracking(atMillis = clock.nowMillis())
        }
    }

    override suspend fun answer(question: VehicleQuestion, vehicleIds: List<LiveVehicleId>) {
        val isLastAnswer = session.edit { log ->
            val answer = VehicleAnswer(question, vehicleIds)
            log.answers += answer
            saver.saveAnswer(log.id, answer)
            diagnostics.log(DiagnosticEvent.QuestionAnswered(log.id, isSure = vehicleIds.isNotEmpty()))
            update { journey ->
                // The earlier answers are already in these rides, and their ride may be gone by now.
                val answered = RideMatches(journey.rides, journey.rejected, vehiclesToFollow = emptySet())
                    .withAnswers(listOf(answer))
                // Found again, because a new match can have changed this one since the player saw it.
                journey.withRides(answered).copy(questions = answered.rides.questions())
            }
            val isLast = session.phase == OngoingJourneyPhase.ASKING &&
                state.value.journeyOrNull?.questions.isNullOrEmpty()
            // If accepting fails now, it is tried again like any other unverified journey.
            if (isLast) update { it.copy(phase = OngoingJourneyPhase.VERIFYING) }
            isLast
        }
        if (isLastAnswer == true) verifier.acceptRides()
    }

    override suspend fun dismiss() {
        session.edit {
            if (session.phase == OngoingJourneyPhase.ENDED) delete()
        }
    }
}
