package com.proj.hslnav.ongoing

import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Tracks whether the app UI is currently resumed, so alerts notify only in the background. */
@Singleton
class AppForegroundState @Inject constructor() {
    private val foreground = AtomicBoolean(false)

    val isInForeground: Boolean
        get() = foreground.get()

    fun setInForeground(inForeground: Boolean) {
        foreground.set(inForeground)
    }
}
