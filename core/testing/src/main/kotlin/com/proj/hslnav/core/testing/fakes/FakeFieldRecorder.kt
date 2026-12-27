package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeFieldRecorder(
    initialStatus: FieldRecorderStatus = FieldRecorderStatus(isEnabled = true, isRecording = true),
) : FieldRecorder {
    private val mutableStatus = MutableStateFlow(initialStatus)
    override val status: StateFlow<FieldRecorderStatus> = mutableStatus.asStateFlow()

    var deleteResult: Result<Unit> = Result.success(Unit)
    var deleteCount: Int = 0
        private set
    val recordedEvents: MutableList<FieldRecordingEvent> = mutableListOf()
    val markedScreens: MutableList<String> = mutableListOf()

    fun setStatus(next: FieldRecorderStatus) {
        mutableStatus.value = next
    }

    override fun setEnabled(enabled: Boolean) {
        mutableStatus.update { it.copy(isEnabled = enabled, isRecording = enabled, stoppedReason = null) }
    }

    override fun markProblem(
        screen: String,
        note: String?,
        ongoingJourneyId: String?,
        ongoingPhase: String?,
    ): Boolean {
        val current = mutableStatus.value
        if (!current.isEnabled || !current.isRecording) return false
        markedScreens += screen
        mutableStatus.update { it.copy(lastMarkEpochMillis = 1_000L) }
        return true
    }

    override suspend fun deleteAllRecordings(): Result<Unit> {
        deleteCount += 1
        if (deleteResult.isSuccess) {
            mutableStatus.update { it.copy(fileCount = 0, totalSizeBytes = 0L) }
        }
        return deleteResult
    }

    override fun record(event: FieldRecordingEvent, flushImmediately: Boolean) {
        if (mutableStatus.value.isEnabled) {
            recordedEvents += event
        }
    }

    override fun recordCrashSynchronously(
        threadName: String,
        exceptionClass: String,
        message: String?,
        stackTrace: List<String>,
    ) = Unit
}
