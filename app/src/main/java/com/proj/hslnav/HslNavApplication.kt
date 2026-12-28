package com.proj.hslnav

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.os.Build
import androidx.core.content.getSystemService
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.diagnostics.ConsentedDiagnostics
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class HslNavApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject internal lateinit var diagnostics: ConsentedDiagnostics

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onCreate() {
        // Before Hilt creates the first singletons in super.onCreate().
        if (BuildConfig.DEBUG) MainThreadGuard.start()
        super.onCreate()
        applicationScope.launch { diagnostics.followConsent() }
        applicationScope.launch { diagnostics.log(DiagnosticEvent.AppStarted(readLastExitReason())) }
        applicationScope.launch(ioDispatcher) { deleteOldFieldRecordings() }
    }

    private fun readLastExitReason(): String? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            null
        } else {
            getSystemService<ActivityManager>()
                ?.let { manager ->
                    runCatching {
                        manager.getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
                    }.getOrNull()
                }
                ?.let { info -> EXIT_REASON_NAMES[info.reason] ?: "CODE_${info.reason}" }
        }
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
