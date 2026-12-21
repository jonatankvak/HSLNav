package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.model.NearbyTransitData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyTransitUiStateTest {
    @Test
    fun emptyDomainResultBecomesEmptyUiState() {
        assertEquals(
            NearbyTransitUiState.Empty,
            Result.success(NearbyTransitData(emptyList())).toNearbyTransitUiState(),
        )
    }

    @Test
    fun configurationFailureIsNotRetryable() {
        val state = Result.failure<NearbyTransitData>(
            NearbyTransitFailure.Configuration(IllegalStateException()),
        ).toNearbyTransitUiState() as NearbyTransitUiState.Error

        assertEquals(NearbyTransitUiError.CONFIGURATION, state.reason)
        assertFalse(state.retryable)
    }

    @Test
    fun connectionFailureIsRetryable() {
        val state = Result.failure<NearbyTransitData>(
            NearbyTransitFailure.Connection(IllegalStateException()),
        ).toNearbyTransitUiState() as NearbyTransitUiState.Error

        assertEquals(NearbyTransitUiError.CONNECTION, state.reason)
        assertTrue(state.retryable)
    }

    @Test
    fun rateLimitDelayIsAvailableToPresentation() {
        val state = Result.failure<NearbyTransitData>(
            NearbyTransitFailure.RateLimited(30, IllegalStateException()),
        ).toNearbyTransitUiState() as NearbyTransitUiState.Error

        assertEquals(NearbyTransitUiError.RATE_LIMITED, state.reason)
        assertEquals(30L, state.retryAfterSeconds)
        assertTrue(state.retryable)
    }
}
