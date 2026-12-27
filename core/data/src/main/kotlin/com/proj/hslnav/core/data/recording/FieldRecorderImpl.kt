package com.proj.hslnav.core.data.recording

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val PREFS_NAME = "hslnav_field_recorder"
private const val KEY_ENABLED = "field_recording_enabled"
private const val PERIODIC_FLUSH_MILLIS = 500L
private const val SNAPSHOT_REFRESH_MILLIS = 5_000L
private const val WRITE_QUEUE_CAPACITY = 4_096

internal val FieldRecordingJson = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
    classDiscriminator = "type"
}

/**
 * Default on-device field recorder (`JON-66`). Stores JSONL files in app-private external storage
 * (`Android/data/<package>/files/field-recordings/`) so they can be pulled over USB even from
 * release builds without root, while staying excluded from cloud backups.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class DefaultFieldRecorder internal constructor(
    private val storage: FieldRecordingStorage,
    private val readEnabledPreference: () -> Boolean,
    private val writeEnabledPreference: (Boolean) -> Unit,
    private val clockMillis: () -> Long,
    writerDispatcher: CoroutineDispatcher,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + writerDispatcher),
) : FieldRecorder {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        storage = FieldRecordingStorage(resolveRecordingsDirectory(context)),
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    private constructor(
        storage: FieldRecordingStorage,
        prefs: SharedPreferences,
    ) : this(
        storage = storage,
        readEnabledPreference = { prefs.getBoolean(KEY_ENABLED, true) },
        writeEnabledPreference = { enabled -> prefs.edit().putBoolean(KEY_ENABLED, enabled).apply() },
        clockMillis = System::currentTimeMillis,
        writerDispatcher = Dispatchers.IO.limitedParallelism(1),
    )

    private val queue = Channel<QueuedWrite>(capacity = WRITE_QUEUE_CAPACITY)
    private val flushSignal = Channel<Unit>(capacity = Channel.CONFLATED)
    private val hasUnflushedWrites = AtomicBoolean(false)
    private val enabledFlag = AtomicBoolean(readEnabledPreference())
    private val stoppedByError = AtomicBoolean(false)

    private val _status = MutableStateFlow(
        FieldRecorderStatus(
            isEnabled = enabledFlag.get(),
            isRecording = enabledFlag.get(),
        ),
    )
    override val status: StateFlow<FieldRecorderStatus> = _status.asStateFlow()

    init {
        scope.launch(writerDispatcher) {
            refreshSnapshot()
            if (enabledFlag.get()) {
                openSessionFile()
            }
            drainQueue()
        }
        scope.launch(writerDispatcher) {
            var lastSnapshotAt = clockMillis()
            for (ignored in flushSignal) {
                delay(PERIODIC_FLUSH_MILLIS)
                val flushed = flushPendingIfActive(
                    isActive = enabledFlag.get() && !stoppedByError.get(),
                    hasUnflushedWrites = hasUnflushedWrites,
                    storage = storage,
                    onIoError = ::stopWithError,
                )
                if (flushed) {
                    val now = clockMillis()
                    if (now - lastSnapshotAt >= SNAPSHOT_REFRESH_MILLIS) {
                        lastSnapshotAt = now
                        refreshSnapshot()
                    }
                }
            }
        }
    }

    override fun setEnabled(enabled: Boolean) {
        writeEnabledPreference(enabled)
        enabledFlag.set(enabled)
        stoppedByError.set(false)
        _status.update {
            it.copy(
                isEnabled = enabled,
                isRecording = enabled,
                stoppedReason = null,
            )
        }
        val toggle = QueuedWrite.Toggle(enabled)
        if (!queue.trySend(toggle).isSuccess) {
            scope.launch { queue.send(toggle) }
        }
    }

    override fun markProblem(
        screen: String,
        note: String?,
        ongoingJourneyId: String?,
        ongoingPhase: String?,
    ): Boolean {
        if (!enabledFlag.get() || stoppedByError.get()) return false
        val now = clockMillis()
        record(
            event = FieldRecordingEvent.ProblemMark(
                ts = now,
                screen = screen,
                note = sanitizeDiagnosticDetail(note),
                ongoingJourneyId = ongoingJourneyId,
                ongoingPhase = ongoingPhase,
            ),
            flushImmediately = true,
        )
        _status.update { it.copy(lastMarkEpochMillis = now) }
        return true
    }

    override suspend fun deleteAllRecordings(): Result<Unit> {
        val result = CompletableDeferred<Result<Unit>>()
        queue.send(QueuedWrite.DeleteAll(result))
        return result.await()
    }

    override fun record(event: FieldRecordingEvent, flushImmediately: Boolean) {
        if (!enabledFlag.get() || stoppedByError.get()) return
        queue.trySend(QueuedWrite.Event(event, flushImmediately))
    }

    @Suppress("TooGenericExceptionCaught")
    override fun recordCrashSynchronously(
        threadName: String,
        exceptionClass: String,
        message: String?,
        stackTrace: List<String>,
    ) {
        if (!enabledFlag.get() || stoppedByError.get()) return
        try {
            val crash = FieldRecordingEvent.Crash(
                ts = clockMillis(),
                thread = threadName,
                exceptionClass = exceptionClass,
                message = sanitizeDiagnosticDetail(message),
                stackTrace = stackTrace.take(MAX_STACK_TRACE_LINES).mapNotNull(::sanitizeDiagnosticDetail),
            )
            val line = FieldRecordingJson.encodeToString(FieldRecordingEvent.serializer(), crash)
            storage.appendLine(line, flushNow = true, syncToDisk = true)
        } catch (_: Throwable) {
            // Never mask the original crash if the disk is full or serialization fails.
        }
    }

    /** Drains queued writes so unit tests can assert files are on disk deterministically. */
    internal suspend fun flushPendingForTest() {
        val marker = CompletableDeferred<Unit>()
        queue.send(QueuedWrite.FlushBarrier(marker))
        marker.await()
    }

    private suspend fun drainQueue() {
        for (item in queue) {
            when (item) {
                is QueuedWrite.Toggle -> if (item.enabled && enabledFlag.get()) {
                    openSessionFile()
                } else if (!item.enabled) {
                    hasUnflushedWrites.set(false)
                    storage.close()
                    refreshSnapshot()
                }
                is QueuedWrite.Event -> if (enabledFlag.get() && !stoppedByError.get()) {
                    writeSerializedEvent(
                        storage = storage,
                        event = item.event,
                        flushImmediately = item.flushImmediately,
                        hasUnflushedWrites = hasUnflushedWrites,
                        flushSignal = flushSignal,
                        onIoError = ::stopWithError,
                    )
                }
                is QueuedWrite.DeleteAll -> item.result.complete(performDeleteAll())
                is QueuedWrite.FlushBarrier -> {
                    hasUnflushedWrites.set(false)
                    runCatching { storage.flush() }.onFailure { failure ->
                        if (failure is IOException) stopWithError(failure)
                    }
                    refreshSnapshot()
                    item.completed.complete(Unit)
                }
            }
        }
    }

    private fun performDeleteAll(): Result<Unit> = try {
        storage.deleteAll()
        stoppedByError.set(false)
        val reopen = enabledFlag.get()
        if (reopen) {
            openSessionFile()
        }
        val updated = storage.snapshot()
        _status.update {
            it.copy(
                isRecording = reopen && !stoppedByError.get(),
                stoppedReason = if (stoppedByError.get()) it.stoppedReason else null,
                fileCount = updated.fileCount,
                totalSizeBytes = updated.totalSizeBytes,
            )
        }
        Result.success(Unit)
    } catch (failure: IOException) {
        Log.w(TAG, "Failed to delete field recordings", failure)
        Result.failure(failure)
    }

    private fun openSessionFile() {
        try {
            storage.openNewFile()
            stoppedByError.set(false)
            val snapshot = storage.snapshot()
            _status.update {
                it.copy(
                    isRecording = enabledFlag.get(),
                    stoppedReason = null,
                    fileCount = snapshot.fileCount,
                    totalSizeBytes = snapshot.totalSizeBytes,
                )
            }
        } catch (failure: IOException) {
            stopWithError(failure)
        }
    }

    private fun stopWithError(failure: IOException) {
        stoppedByError.set(true)
        storage.close()
        val reason = failure.message?.takeIf(String::isNotBlank) ?: "Storage is unavailable or full"
        Log.w(TAG, "Field recording stopped: $reason", failure)
        val snapshot = storage.snapshot()
        _status.update {
            it.copy(
                isRecording = false,
                stoppedReason = reason,
                fileCount = snapshot.fileCount,
                totalSizeBytes = snapshot.totalSizeBytes,
            )
        }
    }

    private fun refreshSnapshot() {
        val snapshot = storage.snapshot()
        _status.update {
            it.copy(
                fileCount = snapshot.fileCount,
                totalSizeBytes = snapshot.totalSizeBytes,
            )
        }
    }

    private sealed interface QueuedWrite {
        data class Toggle(val enabled: Boolean) : QueuedWrite

        data class Event(val event: FieldRecordingEvent, val flushImmediately: Boolean) : QueuedWrite

        data class DeleteAll(val result: CompletableDeferred<Result<Unit>>) : QueuedWrite

        data class FlushBarrier(val completed: CompletableDeferred<Unit>) : QueuedWrite
    }

    private companion object {
        const val TAG = "FieldRecorder"
        const val MAX_STACK_TRACE_LINES = 64
    }
}

internal fun resolveRecordingsDirectory(context: Context): File =
    context.getExternalFilesDir(FieldRecordingStorage.DIRECTORY_NAME)
        ?: File(context.filesDir, FieldRecordingStorage.DIRECTORY_NAME)

private fun flushPendingIfActive(
    isActive: Boolean,
    hasUnflushedWrites: AtomicBoolean,
    storage: FieldRecordingStorage,
    onIoError: (IOException) -> Unit,
): Boolean {
    if (!isActive) {
        hasUnflushedWrites.set(false)
        return false
    }
    return if (hasUnflushedWrites.getAndSet(false)) {
        try {
            storage.flush()
            true
        } catch (failure: IOException) {
            onIoError(failure)
            false
        }
    } else {
        true
    }
}

@Suppress("TooGenericExceptionCaught")
private fun writeSerializedEvent(
    storage: FieldRecordingStorage,
    event: FieldRecordingEvent,
    flushImmediately: Boolean,
    hasUnflushedWrites: AtomicBoolean,
    flushSignal: Channel<Unit>,
    onIoError: (IOException) -> Unit,
) {
    try {
        val line = FieldRecordingJson.encodeToString(FieldRecordingEvent.serializer(), event)
        storage.appendLine(line, flushNow = flushImmediately)
        if (flushImmediately) {
            hasUnflushedWrites.set(false)
        } else {
            hasUnflushedWrites.set(true)
            flushSignal.trySend(Unit)
        }
    } catch (failure: IOException) {
        onIoError(failure)
    } catch (failure: SerializationException) {
        Log.w("FieldRecorder", "Dropped unserializable field-recording event", failure)
    } catch (failure: CancellationException) {
        throw failure
    } catch (failure: RuntimeException) {
        Log.w("FieldRecorder", "Dropped field-recording event after unexpected error", failure)
    }
}

/** No-op fallback for unit tests that do not exercise field recording. */
object NoOpFieldRecorder : FieldRecorder {
    override val status: StateFlow<FieldRecorderStatus> = MutableStateFlow(FieldRecorderStatus(isEnabled = false))
    override fun setEnabled(enabled: Boolean) = Unit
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
