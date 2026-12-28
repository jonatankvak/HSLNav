package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import org.junit.Assert.assertEquals
import org.junit.Test

class JourneyVerificationWorkTest {
    private val finishedAt = 1_000_000L
    private val journey = OngoingJourney(
        id = "journey",
        startedAtEpochMillis = 0L,
        finishedAtEpochMillis = finishedAt,
        phase = OngoingJourneyPhase.VERIFYING,
    )

    @Test
    fun lastAttemptWaitsUntilTheHoldIsOver() {
        val elapsed = 6 * 60 * 60_000L
        assertEquals(MAX_HOLD_MILLIS - elapsed, remainingAt(finishedAt + elapsed))
    }

    @Test
    fun lastAttemptRunsAtOnceWhenTheHoldIsOver() {
        assertEquals(0L, remainingAt(finishedAt + MAX_HOLD_MILLIS + 60_000L))
    }

    @Test
    fun lastAttemptNeverWaitsLongerThanTheHoldWhenTheClockWasMovedBack() {
        assertEquals(MAX_HOLD_MILLIS, remainingAt(finishedAt - 60_000L))
    }

    private fun remainingAt(nowMillis: Long) = JourneyVerificationWork.remainingHoldMillis(journey, nowMillis)
}
