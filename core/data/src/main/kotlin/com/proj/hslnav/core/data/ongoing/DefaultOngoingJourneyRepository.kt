package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.model.LiveVehicleId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

internal class DefaultOngoingJourneyRepository @Inject constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val clock: OngoingJourneyClock,
) : OngoingJourneyRepository {
    override val state: StateFlow<OngoingJourneyState> = session.state

    override suspend fun start(): Result<Unit> = try {
        session.load()
        session.begin(OngoingJourneyLog(id = UUID.randomUUID().toString(), startedAtEpochMillis = clock.nowMillis()))
        Result.success(Unit)
    } catch (failure: SQLException) {
        Result.failure(failure)
    }

    override suspend fun finish() {
        session.load()
        session.edit { finishTracking(atMillis = clock.nowMillis()) }
    }

    override suspend fun answer(question: VehicleQuestion, vehicleId: LiveVehicleId?) {
        session.load()
        val isLastAnswer = session.edit { log ->
            val answer = VehicleAnswer(question, vehicleId)
            log.answers += answer
            saver.saveAnswer(log.id, answer)
            update { it.copy(questions = it.questions - question, rides = it.rides.withAnswers(log.answers)) }
            val isLast = session.phase == OngoingJourneyPhase.ASKING &&
                state.value.journeyOrNull?.questions.isNullOrEmpty()
            // If accepting fails now, it is tried again like any other unverified journey.
            if (isLast) update { it.copy(phase = OngoingJourneyPhase.VERIFYING) }
            isLast
        }
        if (isLastAnswer == true) verifier.acceptRides()
    }

    override suspend fun dismiss() {
        session.load()
        session.edit { if (session.phase == OngoingJourneyPhase.ENDED) delete() }
    }
}
