package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.model.LiveVehicleId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

internal class DefaultOngoingJourneyRepository @Inject constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val clock: OngoingJourneyClock,
    private val fieldRecorder: FieldRecorder,
) : OngoingJourneyRepository {
    internal constructor(
        session: OngoingJourneySession,
        verifier: OngoingJourneyVerifier,
        clock: OngoingJourneyClock,
    ) : this(session, verifier, clock, NoOpFieldRecorder)

    override val state: StateFlow<OngoingJourneyState> = session.state

    override suspend fun start(): Result<Unit> = try {
        session.load()
        val id = UUID.randomUUID().toString()
        val now = clock.nowMillis()
        session.begin(OngoingJourneyLog(id = id, startedAtEpochMillis = now))
        fieldRecorder.record(
            FieldRecordingEvent.OngoingEvent(
                ts = now,
                journeyId = state.value.journeyOrNull?.id ?: id,
                action = "start",
                phase = state.value.journeyOrNull?.phase?.name,
            ),
            flushImmediately = true,
        )
        Result.success(Unit)
    } catch (failure: SQLException) {
        Result.failure(failure)
    }

    override suspend fun finish() {
        session.load()
        session.edit { log ->
            val now = clock.nowMillis()
            fieldRecorder.record(
                FieldRecordingEvent.OngoingEvent(
                    ts = now,
                    journeyId = log.id,
                    action = "finish",
                    phase = OngoingJourneyPhase.VERIFYING.name,
                ),
                flushImmediately = true,
            )
            finishTracking(atMillis = now)
        }
    }

    override suspend fun answer(question: VehicleQuestion, vehicleId: LiveVehicleId?) {
        session.load()
        val isLastAnswer = session.edit { log ->
            val answer = VehicleAnswer(question, vehicleId)
            log.answers += answer
            saver.saveAnswer(log.id, answer)
            fieldRecorder.record(
                FieldRecordingEvent.OngoingEvent(
                    ts = clock.nowMillis(),
                    journeyId = log.id,
                    action = "answer",
                    phase = session.phase?.name,
                    detail = vehicleId?.let { "${it.operatorId}/${it.vehicleNumber}" } ?: "not_sure",
                ),
                flushImmediately = true,
            )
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
        session.edit { log ->
            if (session.phase == OngoingJourneyPhase.ENDED) {
                fieldRecorder.record(
                    FieldRecordingEvent.OngoingEvent(
                        ts = clock.nowMillis(),
                        journeyId = log.id,
                        action = "dismiss",
                        phase = OngoingJourneyPhase.ENDED.name,
                    ),
                    flushImmediately = true,
                )
                delete()
            }
        }
    }
}
