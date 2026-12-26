package com.proj.hslnav.core.data.ongoing

import javax.inject.Inject

/** Wall-clock time, like the times of locations and vehicle positions. */
internal open class OngoingJourneyClock @Inject constructor() {
    open fun nowMillis(): Long = System.currentTimeMillis()
}
