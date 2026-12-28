package com.proj.hslnav.core.data.ongoing

import android.os.SystemClock
import javax.inject.Inject

internal open class OngoingJourneyClock @Inject constructor() {
    /** Wall-clock time, like the times of locations and vehicle positions. */
    open fun nowMillis(): Long = System.currentTimeMillis()

    /** For measuring how long something takes. Unlike [nowMillis], it never jumps. */
    open fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
}
