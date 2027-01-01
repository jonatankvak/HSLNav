package com.helstop.feature.explore

import com.helstop.core.data.nearby.NearbyTransitFailure
import com.helstop.core.model.NearbyTransitData

sealed interface NearbyTransitUiState {
    data object Loading : NearbyTransitUiState

    data class Content(
        val freshness: StopsFreshness = StopsFreshness.CURRENT,
    ) : NearbyTransitUiState

    data object Empty : NearbyTransitUiState

    /** There are no stops to show, not even saved ones. */
    data class Error(
        /** True when the player can do something about it. */
        val isInternetProblem: Boolean,
    ) : NearbyTransitUiState
}

enum class StopsFreshness {
    CURRENT,

    /** Saved earlier, because the newest ones could not be loaded. */
    OFFLINE,

    /** The player asked for a refresh, and it did not work. */
    STILL_OFFLINE,
}

internal fun Result<NearbyTransitData>.toNearbyTransitUiState(): NearbyTransitUiState = fold(
    onSuccess = { data ->
        when {
            data.items.isEmpty() -> NearbyTransitUiState.Empty
            data.isOfflineFallback -> NearbyTransitUiState.Content(StopsFreshness.OFFLINE)
            else -> NearbyTransitUiState.Content()
        }
    },
    onFailure = { NearbyTransitUiState.Error(isInternetProblem = it is NearbyTransitFailure.Connection) },
)
