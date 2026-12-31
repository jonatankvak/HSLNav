package com.proj.hslnav

import android.os.StrictMode
import android.os.strictmode.Violation
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/** The Kotlin packages of this app. The application ID is different (`com.helstop.app`). */
internal const val OWN_CODE = "com.proj.hslnav"

private const val TAG = "MainThreadGuard"
private val PLATFORM =
    listOf("android.", "com.android.", "dalvik.", "java.", "javax.", "jdk.", "kotlin.", "libcore.", "sun.")

/**
 * Debug builds only: reports when our own code uses the disk on the main thread.
 * Libraries do this too, for example MapLibre when it loads its native code, but we cannot fix
 * those. Network use crashes the app, whoever causes it, as Android does by default. See the
 * log with `adb logcat -s MainThreadGuard`. `JourneyLoopTest` fails on a violation.
 */
internal object MainThreadGuard {
    val violations = CopyOnWriteArrayList<Violation>()

    /** Call on the main thread, because StrictMode only watches the thread that turns it on. */
    fun start() {
        violations.clear()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyDeathOnNetwork()
                .penaltyListener(Runnable::run, ::report)
                .build(),
        )
    }

    private fun report(violation: Violation) {
        val caller = violation.stackTrace.firstOrNull { frame -> PLATFORM.none(frame.className::startsWith) }
        if (caller?.className?.startsWith(OWN_CODE) != true) return
        violations += violation
        Log.e(TAG, "Disk use on the main thread", violation)
    }
}
