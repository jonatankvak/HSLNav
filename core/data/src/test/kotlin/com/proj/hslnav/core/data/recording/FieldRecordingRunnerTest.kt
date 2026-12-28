package com.proj.hslnav.core.data.recording

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FieldRecordingRunnerTest {

    @Test
    fun yieldsVehicleFeedDuringLoadingTrackingAndVerifyingAndStopsWhenDisabled() = runTest {
        val recorder = RecordingFakeFieldRecorder()
        val ongoingState = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)
        val ongoingRepo = object : OngoingJourneyRepository {
            override val state: StateFlow<OngoingJourneyState> = ongoingState.asStateFlow()
            override suspend fun start(): Result<Unit> = Result.success(Unit)
            override suspend fun finish() = Unit
            override suspend fun answer(question: VehicleQuestion, vehicleId: LiveVehicleId?) = Unit
            override suspend fun dismiss() = Unit
        }
        val locationRepo = object : LocationRepository {
            override fun observeLocation(): Flow<LocationState> =
                MutableStateFlow<LocationState>(LocationState.Fix(GeoPoint(60.17, 24.94), 8f, 1_000L))
            override fun hasPrecisePermission(): Boolean = true
            override fun refresh() = Unit
        }
        var activeVehicleCollectors = 0
        val vehicleRepo = object : LiveVehicleRepository {
            override fun observeNearbyVehicles(
                positions: Flow<GeoPoint>,
                followVehicles: Flow<Set<LiveVehicleId>>,
            ): Flow<LiveVehicles> = flow {
                activeVehicleCollectors += 1
                try {
                    awaitCancellation()
                } finally {
                    activeVehicleCollectors -= 1
                }
            }

            override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> = flow {
                awaitCancellation()
            }
        }

        val runner = FieldRecordingRunner(
            fieldRecorder = recorder,
            locationRepository = locationRepo,
            liveVehicleRepository = vehicleRepo,
            ongoingJourneyRepository = ongoingRepo,
            applicationScope = backgroundScope,
        )

        val job = backgroundScope.launch { runner.runWhileAppOpen() }
        runCurrent()
        assertEquals("Must not open MQTT while ongoing state is Loading", 0, activeVehicleCollectors)

        ongoingState.value = OngoingJourneyState.None
        runCurrent()
        assertEquals("Opens foreground vehicle feed when idle and recording", 1, activeVehicleCollectors)

        ongoingState.value = OngoingJourneyState.Active(journey(OngoingJourneyPhase.TRACKING))
        runCurrent()
        assertEquals("Yields vehicle feed during TRACKING", 0, activeVehicleCollectors)

        ongoingState.value = OngoingJourneyState.Active(journey(OngoingJourneyPhase.VERIFYING))
        runCurrent()
        assertEquals("Yields vehicle feed during VERIFYING", 0, activeVehicleCollectors)

        ongoingState.value = OngoingJourneyState.Active(journey(OngoingJourneyPhase.ASKING))
        runCurrent()
        assertEquals("Resumes foreground vehicle feed during ASKING", 1, activeVehicleCollectors)

        recorder.setEnabled(false)
        runCurrent()
        assertEquals("Stops vehicle feed immediately when recording is toggled off", 0, activeVehicleCollectors)

        recorder.setEnabled(true)
        runCurrent()
        assertEquals(1, activeVehicleCollectors)

        job.cancel()
        runCurrent()
        assertEquals(0, activeVehicleCollectors)
    }

    private fun journey(phase: OngoingJourneyPhase) = OngoingJourney(
        id = "j-1",
        startedAtEpochMillis = 1_000L,
        finishedAtEpochMillis = null,
        phase = phase,
    )

    private class RecordingFakeFieldRecorder : FieldRecorder {
        private val mutableStatus = MutableStateFlow(FieldRecorderStatus(isEnabled = true, isRecording = true))
        override val status: StateFlow<FieldRecorderStatus> = mutableStatus.asStateFlow()
        override fun setEnabled(enabled: Boolean) {
            mutableStatus.update { it.copy(isEnabled = enabled, isRecording = enabled) }
        }
        override fun markProblem(
            screen: String,
            note: String?,
            ongoingJourneyId: String?,
            ongoingPhase: String?,
        ): Boolean = false
        override suspend fun deleteAllRecordings(): Result<Unit> = Result.success(Unit)
        override fun record(event: FieldRecordingEvent, flushImmediately: Boolean) = Unit
        override fun recordCrashSynchronously(
            threadName: String,
            exceptionClass: String,
            message: String?,
            stackTrace: List<String>,
        ) = Unit
    }
}
