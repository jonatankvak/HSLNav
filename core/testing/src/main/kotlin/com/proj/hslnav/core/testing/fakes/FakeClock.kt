package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.DeviceClock

/** Keep the two times different, so that a test fails when the code uses the wrong one. */
class FakeClock(
    private val elapsed: () -> Long = { 0L },
    private val now: () -> Long,
) : DeviceClock() {
    override fun nowMillis(): Long = now()

    override fun elapsedMillis(): Long = elapsed()
}
