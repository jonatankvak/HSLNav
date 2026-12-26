package com.proj.hslnav.core.network

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetryAfterTest {
    private val now = Instant.parse("2026-09-11T12:00:00Z")

    @Test
    fun parsesDeltaSeconds() {
        assertEquals(120L, "120".parseRetryAfterSeconds(now))
        assertEquals(0L, "0".parseRetryAfterSeconds(now))
        assertEquals(45L, "  45  ".parseRetryAfterSeconds(now))
    }

    @Test
    fun rejectsNegativeDeltaSeconds() {
        assertNull("-1".parseRetryAfterSeconds(now))
        assertNull("-120".parseRetryAfterSeconds(now))
    }

    @Test
    fun parsesHttpDate() {
        assertEquals(60L, "Fri, 11 Sep 2026 12:01:00 GMT".parseRetryAfterSeconds(now))
    }

    @Test
    fun clampsPastHttpDateToZero() {
        assertEquals(0L, "Fri, 11 Sep 2026 11:55:00 GMT".parseRetryAfterSeconds(now))
    }

    @Test
    fun rejectsInvalidOrBlankValue() {
        assertNull("later".parseRetryAfterSeconds(now))
        assertNull("   ".parseRetryAfterSeconds(now))
    }
}
