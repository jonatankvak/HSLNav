package com.proj.hslnav.core.data

internal class FakeClock(private val millis: () -> Long) : DeviceClock() {
    override fun nowMillis(): Long = millis()

    override fun elapsedMillis(): Long = millis()
}
