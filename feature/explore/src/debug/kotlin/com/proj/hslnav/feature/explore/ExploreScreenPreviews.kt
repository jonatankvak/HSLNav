package com.proj.hslnav.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenPopulatedPreview() {
    val sampleStop = NearbyTransitItem(
        location = TransitLocation(
            id = "HSL:1020601",
            name = "Rautatientori",
            position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO, TransitMode.TRAM),
        ),
        walkingDistanceMeters = 120,
    )
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop)),
                selectedStopId = sampleStop.location.id,
                isExploringRemotely = true,
            ),
            onSelectModeFilter = {},
            onSelectStop = {},
            onRecenterMap = {},
            onRetry = {},
            onStartJourney = {},
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HslNavTheme.colors.canvas),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenLoadingPreview() {
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Loading),
            onSelectModeFilter = {},
            onSelectStop = {},
            onRecenterMap = {},
            onRetry = {},
            onStartJourney = {},
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HslNavTheme.colors.canvas),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenErrorPreview() {
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Error(
                    reason = NearbyTransitUiError.CONNECTION,
                    retryable = true,
                ),
            ),
            onSelectModeFilter = {},
            onSelectStop = {},
            onRecenterMap = {},
            onRetry = {},
            onStartJourney = {},
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HslNavTheme.colors.canvas),
            )
        }
    }
}
