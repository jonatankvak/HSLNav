package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.model.NearbyTransitData

sealed interface NearbyTransitUiState {
    data object Loading : NearbyTransitUiState

    data class Content(
        val isOfflineFallback: Boolean = false,
    ) : NearbyTransitUiState

    data object Empty : NearbyTransitUiState

    /** Loading failed. [title] and [message] are shown to the player. */
    data class Error(
        val title: String,
        val message: String,
        val retryable: Boolean,
    ) : NearbyTransitUiState
}

internal fun Result<NearbyTransitData>.toNearbyTransitUiState(): NearbyTransitUiState = fold(
    onSuccess = { data ->
        if (data.items.isEmpty()) {
            NearbyTransitUiState.Empty
        } else {
            NearbyTransitUiState.Content(isOfflineFallback = data.isOfflineFallback)
        }
    },
    onFailure = Throwable::toNearbyTransitError,
)

private fun Throwable.toNearbyTransitError(): NearbyTransitUiState.Error = when (this) {
    is NearbyTransitFailure.InvalidQuery -> NearbyTransitUiState.Error(
        title = "Invalid area query",
        message = "Unable to query stops for this location.",
        retryable = false,
    )

    is NearbyTransitFailure.Configuration,
    is NearbyTransitFailure.Authorization,
    is NearbyTransitFailure.RequestRejected,
    -> NearbyTransitUiState.Error(
        title = "Transit data unavailable",
        message = "Digitransit API key is missing or not authorized.",
        retryable = false,
    )

    is NearbyTransitFailure.Connection -> NearbyTransitUiState.Error(
        title = "Unable to load stops",
        message = "Check your internet connection and try again.",
        retryable = true,
    )

    is NearbyTransitFailure.RateLimited -> NearbyTransitUiState.Error(
        title = "Too many requests",
        message = retryAfterSeconds?.let { "Digitransit rate limit reached. Try again in ${it}s." }
            ?: "Digitransit rate limit reached. Please try again shortly.",
        retryable = true,
    )

    is NearbyTransitFailure.InvalidResponse -> NearbyTransitUiState.Error(
        title = "Unexpected transit data",
        message = "The transit service returned an unreadable response.",
        retryable = true,
    )

    else -> NearbyTransitUiState.Error(
        title = "Could not load stops",
        message = "Something went wrong while fetching nearby stops.",
        retryable = true,
    )
}
