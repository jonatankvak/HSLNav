package com.proj.hslnav

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.os.Build
import androidx.core.content.getSystemService
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.FieldRecordingRunner
import com.proj.hslnav.core.data.recording.sanitizeDiagnosticDetail
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class HslNavApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var fieldRecorder: FieldRecorder

    /** Lazy, so that starting the app without a screen does not create the network and location clients here. */
    @Inject lateinit var fieldRecordingRunner: Lazy<FieldRecordingRunner>

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        // Before Hilt creates the first singletons in super.onCreate().
        if (BuildConfig.DEBUG) MainThreadGuard.start()
        super.onCreate()
        installCrashRecorder()
        val startedAt = System.currentTimeMillis()
        applicationScope.launch {
            recordAppStart(startedAt)
            fieldRecordingRunner.get().startLocationDiagnosticsBridge()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun installCrashRecorder() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                fieldRecorder.recordCrashSynchronously(
                    threadName = thread.name,
                    exceptionClass = throwable.javaClass.name,
                    message = throwable.message,
                    stackTrace = throwable.stackTraceToString().lineSequence().toList(),
                )
            } catch (_: Throwable) {
                // Never mask the original uncaught exception if crash logging fails.
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun recordAppStart(startedAt: Long) {
        val lastExit = readLastProcessExit()
        fieldRecorder.record(
            event = FieldRecordingEvent.AppStart(
                ts = startedAt,
                sessionId = UUID.randomUUID().toString(),
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                isDebug = BuildConfig.DEBUG,
                sdkInt = Build.VERSION.SDK_INT,
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                lastExitReason = lastExit?.reason,
                lastExitDescription = lastExit?.description,
                lastExitTimestampMs = lastExit?.timestampMillis,
            ),
            flushImmediately = true,
        )
    }

    private fun readLastProcessExit(): ProcessExitSummary? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            null
        } else {
            getSystemService<ActivityManager>()
                ?.let { manager ->
                    runCatching {
                        manager.getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
                    }.getOrNull()
                }
                ?.let { info ->
                    ProcessExitSummary(
                        reason = EXIT_REASON_NAMES[info.reason] ?: "CODE_${info.reason}",
                        description = sanitizeDiagnosticDetail(info.description),
                        timestampMillis = info.timestamp,
                    )
                }
        }

    private data class ProcessExitSummary(
        val reason: String,
        val description: String?,
        val timestampMillis: Long,
    )
}

private val EXIT_REASON_NAMES: Map<Int, String> = mapOf(
    ApplicationExitInfo.REASON_ANR to "ANR",
    ApplicationExitInfo.REASON_CRASH to "CRASH",
    ApplicationExitInfo.REASON_CRASH_NATIVE to "CRASH_NATIVE",
    ApplicationExitInfo.REASON_DEPENDENCY_DIED to "DEPENDENCY_DIED",
    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE to "EXCESSIVE_RESOURCE_USAGE",
    ApplicationExitInfo.REASON_EXIT_SELF to "EXIT_SELF",
    ApplicationExitInfo.REASON_INITIALIZATION_FAILURE to "INITIALIZATION_FAILURE",
    ApplicationExitInfo.REASON_LOW_MEMORY to "LOW_MEMORY",
    ApplicationExitInfo.REASON_OTHER to "OTHER",
    ApplicationExitInfo.REASON_PERMISSION_CHANGE to "PERMISSION_CHANGE",
    ApplicationExitInfo.REASON_SIGNALED to "SIGNALED",
    ApplicationExitInfo.REASON_USER_REQUESTED to "USER_REQUESTED",
    ApplicationExitInfo.REASON_USER_STOPPED to "USER_STOPPED",
)
