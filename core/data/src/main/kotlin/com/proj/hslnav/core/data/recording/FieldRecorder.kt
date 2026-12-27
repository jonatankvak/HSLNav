package com.proj.hslnav.core.data.recording

import kotlinx.coroutines.flow.StateFlow

/** Current state of the on-device field recorder (`JON-66`). */
data class FieldRecorderStatus(
    val isEnabled: Boolean = true,
    val isRecording: Boolean = false,
    val stoppedReason: String? = null,
    val fileCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val lastMarkEpochMillis: Long? = null,
)

/**
 * Records full-rate diagnostic events into on-device JSONL files (one per app start) for
 * debugging real transit trips (`docs/adr/0005-on-device-field-recording.md`).
 *
 * Recordings stay strictly on the phone and are never uploaded or backed up. Nothing is written
 * while [FieldRecorderStatus.isEnabled] is false.
 */
interface FieldRecorder {
    val status: StateFlow<FieldRecorderStatus>

    /** Persists the toggle; turning off stops writing immediately, turning on starts a new file. */
    fun setEnabled(enabled: Boolean)

    /** Marks a moment the player noticed a problem on a real trip. Returns false when not recording. */
    fun markProblem(
        screen: String = "explore",
        note: String? = null,
        ongoingJourneyId: String? = null,
        ongoingPhase: String? = null,
    ): Boolean

    /** Deletes all recordings on the phone. */
    suspend fun deleteAllRecordings(): Result<Unit>

    /** Records an event when recording is enabled. Never throws and never includes API keys. */
    fun record(event: FieldRecordingEvent, flushImmediately: Boolean = false)

    /**
     * Synchronously writes and fsyncs a crash record on the crashing thread before Android's
     * default uncaught-exception handler terminates the process.
     */
    fun recordCrashSynchronously(
        threadName: String,
        exceptionClass: String,
        message: String?,
        stackTrace: List<String>,
    )
}
