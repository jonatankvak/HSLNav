package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.nearby.NearbyTransitFailure
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem

sealed interface NearbyTransitUiState {
    data object Loading : NearbyTransitUiState

    data class Content(
        val items: List<NearbyTransitItem>,
        val isOfflineFallback: Boolean = false,
    ) : NearbyTransitUiState

    data object Empty : NearbyTransitUiState

    data class Error(
        val reason: NearbyTransitUiError,
        val retryable: Boolean,
        val retryAfterSeconds: Long? = null,
    ) : NearbyTransitUiState
}

enum class NearbyTransitUiError {
    CONFIGURATION,
    INVALID_REQUEST,
    CONNECTION,
    RATE_LIMITED,
    INVALID_RESPONSE,
    UNKNOWN,
}

fun Result<NearbyTransitData>.toNearbyTransitUiState(): NearbyTransitUiState = fold(
    onSuccess = { data ->
        if (data.items.isEmpty()) {
            NearbyTransitUiState.Empty
        } else {
            NearbyTransitUiState.Content(
                items = data.items,
                isOfflineFallback = data.isOfflineFallback,
            )
        }
    },
    onFailure = { error ->
        when (error) {
            is NearbyTransitFailure.InvalidQuery -> NearbyTransitUiState.Error(
                NearbyTransitUiError.INVALID_REQUEST,
                retryable = false,
            )

            is NearbyTransitFailure.Configuration -> NearbyTransitUiState.Error(
                NearbyTransitUiError.CONFIGURATION,
                retryable = false,
            )

            is NearbyTransitFailure.Connection -> NearbyTransitUiState.Error(
                NearbyTransitUiError.CONNECTION,
                retryable = true,
            )

            is NearbyTransitFailure.RateLimited -> NearbyTransitUiState.Error(
                NearbyTransitUiError.RATE_LIMITED,
                retryable = true,
                retryAfterSeconds = error.retryAfterSeconds,
            )

            is NearbyTransitFailure.Authorization,
            is NearbyTransitFailure.RequestRejected,
            -> NearbyTransitUiState.Error(
                NearbyTransitUiError.CONFIGURATION,
                retryable = false,
            )

            is NearbyTransitFailure.InvalidResponse -> NearbyTransitUiState.Error(
                NearbyTransitUiError.INVALID_RESPONSE,
                retryable = true,
            )

            else -> NearbyTransitUiState.Error(NearbyTransitUiError.UNKNOWN, retryable = true)
        }
    },
)
