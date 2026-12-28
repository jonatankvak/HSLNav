package com.proj.hslnav.core.data

import android.os.SystemClock
import javax.inject.Inject

/** The phone's clock. Tests override it to control time. */
internal open class DeviceClock @Inject constructor() {
    /** Wall-clock time, like the times of locations and vehicle positions. */
    open fun nowMillis(): Long = System.currentTimeMillis()

    /** For measuring how long something takes. Unlike [nowMillis], it never jumps. */
    open fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
}
