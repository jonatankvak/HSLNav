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
import com.proj.hslnav.core.model.PlayerLevel
import com.proj.hslnav.core.model.SuggestedChallenge
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenNewPlayerPreview() {
    val sampleStop = samplePreviewStop()
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(),
                stops = ExploreStops(listOf(sampleStop)),
                currentTerritory = ExploreCurrentTerritory(discoveredCount = 0, claimCount = 8),
                progression = NewPlayerProgression.copy(
                    trackedNetworkDiscoveredCount = 0,
                    trackedNetworkTotalCount = 106,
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

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenPopulatedPreview() {
    val sampleStop = samplePreviewStop()
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(),
                stops = ExploreStops(listOf(sampleStop), discoveredLocationIds = setOf(sampleStop.location.id)),
                selectedStopId = sampleStop.location.id,
                currentTerritory = ExploreCurrentTerritory(discoveredCount = 4, claimCount = 8),
                progression = NewPlayerProgression.copy(
                    level = PlayerLevel(
                        level = 3,
                        totalXp = 175,
                        currentLevelMinXp = 125,
                        nextLevelMinXp = 225,
                    ),
                    totalXp = 175,
                    trackedNetworkDiscoveredCount = 6,
                    trackedNetworkTotalCount = 106,
                    activeSuggestedChallenge = SuggestedChallenge(
                        id = "challenge-discover-8",
                        stepOrder = 3,
                        title = "Discover 8 transit locations",
                        description = "Expand your personal map to 8 unique stops or stations.",
                        xpReward = 40,
                        currentCount = 6,
                        targetCount = 8,
                        isCompleted = false,
                    ),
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
                    title = "Unable to load stops",
                    message = "Check your internet connection and try again.",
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

private fun samplePreviewStop(): NearbyTransitItem = NearbyTransitItem(
    location = TransitLocation(
        id = "HSL:1020601",
        name = "Rautatientori",
        position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
        kind = TransitLocationKind.STATION,
        modes = setOf(TransitMode.METRO, TransitMode.TRAM),
    ),
    walkingDistanceMeters = 120,
)
