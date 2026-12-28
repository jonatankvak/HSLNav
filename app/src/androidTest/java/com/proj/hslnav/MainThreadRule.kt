package com.proj.hslnav

import android.os.StrictMode
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Fails a test in which our own code used the disk or the network on the main thread. */
class MainThreadRule : TestWatcher() {
    override fun starting(description: Description) = onMainThread(MainThreadGuard::start)

    override fun succeeded(description: Description) {
        val violations = MainThreadGuard.violations.map { it.stackTraceToString() }
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
    }

    override fun finished(description: Description) = onMainThread {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
    }

    private fun onMainThread(action: () -> Unit) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
}
