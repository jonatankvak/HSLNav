package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.LiveVehicleId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

internal class DefaultOngoingJourneyRepository @Inject constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val clock: DeviceClock,
    private val fieldRecorder: FieldRecorder,
) : OngoingJourneyRepository {
    override val state: StateFlow<OngoingJourneyState> = session.state

    override suspend fun start(): Result<Unit> = try {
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
            update { journey ->
                val answered = RideMatches(journey.rides, journey.rejected, vehiclesToFollow = emptySet())
                    .withAnswers(log.answers)
                journey.copy(
                    questions = journey.questions - question,
                    rides = answered.rides,
                    rejected = answered.rejected,
                )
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
