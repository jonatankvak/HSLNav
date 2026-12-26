package com.proj.hslnav.ongoing

import org.junit.Assert.assertEquals
import org.junit.Test

class VerifyOngoingJourneyJobTest {
    @Test
    fun remainingWaitSubtractsElapsedHoldTime() {
        val finishedAt = 1_000_000L
        val elapsed = 6 * 60 * 60_000L
        assertEquals(
            VerifyOngoingJourneyJob.MAX_WAIT_MILLIS - elapsed,
            VerifyOngoingJourneyJob.remainingWaitMillis(finishedAt, nowMillis = finishedAt + elapsed),
        )
    }

    @Test
    fun remainingWaitClampsToZeroAfterHoldExpires() {
        val finishedAt = 1_000_000L
        assertEquals(
            0L,
            VerifyOngoingJourneyJob.remainingWaitMillis(
                finishedAt,
                nowMillis = finishedAt + VerifyOngoingJourneyJob.MAX_WAIT_MILLIS + 60_000L,
            ),
        )
    }

    @Test
    fun remainingWaitFallsBackToFullWindowWhenFinishTimeUnknown() {
        assertEquals(
            VerifyOngoingJourneyJob.MAX_WAIT_MILLIS,
            VerifyOngoingJourneyJob.remainingWaitMillis(finishedAtEpochMillis = null, nowMillis = 5_000L),
        )
    }
}
