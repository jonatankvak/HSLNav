package com.proj.hslnav.core.data.recording

import android.util.Log
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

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
internal class DefaultFieldRecorder @Inject constructor(
    private val storage: FieldRecordingStorage,
    setting: FieldRecordingSetting,
    @param:ApplicationScope private val scope: CoroutineScope,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : FieldRecorder {
    private val writerDispatcher = ioDispatcher.limitedParallelism(1)
    private val queue = Channel<QueuedWrite>(capacity = WRITE_QUEUE_CAPACITY)
    private val flushSignal = Channel<Unit>(capacity = Channel.CONFLATED)
    private val hasUnflushedWrites = AtomicBoolean(false)
    private val switch = FieldRecordingSwitch(setting)
    private val stoppedByError = AtomicBoolean(false)

    private val _status = MutableStateFlow(FieldRecorderStatus(isEnabled = false))
    override val status: StateFlow<FieldRecorderStatus> = _status.asStateFlow()

    init {
        scope.launch(writerDispatcher) {
            val isOn = switch.load()
            // Read again here, because the player may have changed it since.
            _status.update { it.copy(isEnabled = switch.isOn, isRecording = switch.isOn) }
            refreshSnapshot()
            if (isOn) {
                openSessionFile()
            }
            drainQueue()
        }
        scope.launch(writerDispatcher) {
            var lastSnapshotAt = System.currentTimeMillis()
            for (ignored in flushSignal) {
                delay(PERIODIC_FLUSH_MILLIS)
                val flushed = flushPendingIfActive(
                    isActive = switch.isOn && !stoppedByError.get(),
                    hasUnflushedWrites = hasUnflushedWrites,
                    storage = storage,
                    onIoError = ::stopWithError,
                )
                if (flushed) {
                    val now = System.currentTimeMillis()
                    if (now - lastSnapshotAt >= SNAPSHOT_REFRESH_MILLIS) {
                        lastSnapshotAt = now
                        refreshSnapshot()
                    }
                }
            }
        }
    }

    override fun setEnabled(enabled: Boolean) {
        switch.set(enabled)
        stoppedByError.set(false)
        _status.update {
            it.copy(
                isEnabled = enabled,
                isRecording = enabled,
                stoppedReason = null,
            )
        }
        if (!queue.trySend(QueuedWrite.Toggle).isSuccess) {
            scope.launch { queue.send(QueuedWrite.Toggle) }
        }
    }

    override fun markProblem(
        screen: String,
        note: String?,
        ongoingJourneyId: String?,
        ongoingPhase: String?,
    ): Boolean {
        if (switch.isOff || stoppedByError.get()) return false
        val now = System.currentTimeMillis()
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
        if (switch.isOff || stoppedByError.get()) return
        queue.trySend(QueuedWrite.Event(event, flushImmediately))
    }

    @Suppress("TooGenericExceptionCaught")
    override fun recordCrashSynchronously(
        threadName: String,
        exceptionClass: String,
        message: String?,
        stackTrace: List<String>,
    ) {
        try {
            if (!switch.loadBlocking() || stoppedByError.get()) return
            // The writer has no time left, and what happened just before the crash matters most.
            generateSequence { queue.tryReceive().getOrNull() }
                .filterIsInstance<QueuedWrite.Event>()
                .forEach { writeSerializedEvent(storage, it.event, false, hasUnflushedWrites, flushSignal) {} }
            val crash = FieldRecordingEvent.Crash(
                ts = System.currentTimeMillis(),
                thread = threadName,
                exceptionClass = exceptionClass,
                message = sanitizeDiagnosticDetail(message),
                stackTrace = stackTrace.take(MAX_STACK_TRACE_LINES).mapNotNull(::sanitizeDiagnosticDetail),
            )
            storage.appendLine(crash.toJsonLine(), flushNow = true, syncToDisk = true)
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
                is QueuedWrite.Toggle -> {
                    val isOn = switch.isOn
                    switch.save(isOn)
                    if (isOn) {
                        openSessionFile()
                    } else {
                        hasUnflushedWrites.set(false)
                        storage.close()
                        refreshSnapshot()
                    }
                }
                is QueuedWrite.Event -> if (switch.isOn && !stoppedByError.get()) {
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
        val reopen = switch.isOn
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
                    isRecording = switch.isOn,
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
        /** Applies the latest choice, because toggles may arrive out of order when the queue is full. */
        data object Toggle : QueuedWrite

        data class Event(val event: FieldRecordingEvent, val flushImmediately: Boolean) : QueuedWrite

        data class DeleteAll(val result: CompletableDeferred<Result<Unit>>) : QueuedWrite

        data class FlushBarrier(val completed: CompletableDeferred<Unit>) : QueuedWrite
    }

    private companion object {
        const val TAG = "FieldRecorder"
        const val MAX_STACK_TRACE_LINES = 64
    }
}

private fun FieldRecordingEvent.toJsonLine(): String =
    FieldRecordingJson.encodeToString(FieldRecordingEvent.serializer(), this)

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
        storage.appendLine(event.toJsonLine(), flushNow = flushImmediately)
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
