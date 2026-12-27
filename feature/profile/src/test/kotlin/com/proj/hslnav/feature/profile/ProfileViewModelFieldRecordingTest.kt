package com.proj.hslnav.feature.profile

import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.testing.fakes.FakeDataAttributionRepository
import com.proj.hslnav.core.testing.fakes.FakeFieldRecorder
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelFieldRecordingTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun toggleAndDeleteRecordingsUpdateFieldRecorderAndFailureState() = runTest(testDispatcher) {
        val recorder = FakeFieldRecorder(
            FieldRecorderStatus(isEnabled = true, isRecording = true, fileCount = 2, totalSizeBytes = 4_096L),
        )
        val viewModel = ProfileViewModel(
            progressionRepository = FakeProgressionRepository(),
            journeyRepository = FakeJourneyRepository(),
            dataAttributionRepository = FakeDataAttributionRepository(),
            computation = testDispatcher,
            fieldRecorder = recorder,
        )

        assertTrue(viewModel.fieldRecorderStatus.value.isEnabled)
        viewModel.onToggleFieldRecording(false)
        assertFalse(viewModel.fieldRecorderStatus.value.isEnabled)

        recorder.deleteResult = Result.failure(IllegalStateException("io"))
        viewModel.onDeleteRecordings()
        advanceUntilIdle()
        assertTrue(viewModel.deleteRecordingsFailed.value)

        recorder.deleteResult = Result.success(Unit)
        viewModel.onDeleteRecordings()
        advanceUntilIdle()
        assertFalse(viewModel.deleteRecordingsFailed.value)
        assertEquals(2, recorder.deleteCount)
        assertEquals(0, viewModel.fieldRecorderStatus.value.fileCount)
    }

    @Test
    fun formatFieldRecorderStatusDescribesStoppedOffAndActiveStates() {
        assertEquals(
            "Stopped: disk full",
            formatFieldRecorderStatus(
                FieldRecorderStatus(isEnabled = true, isRecording = false, stoppedReason = "disk full"),
            ),
        )
        assertEquals("Off", formatFieldRecorderStatus(FieldRecorderStatus(isEnabled = false, isRecording = false)))
        assertEquals(
            "On · 2 files · 2.0 KB",
            formatFieldRecorderStatus(
                FieldRecorderStatus(isEnabled = true, isRecording = true, fileCount = 2, totalSizeBytes = 2_048L),
            ),
        )
    }
}
