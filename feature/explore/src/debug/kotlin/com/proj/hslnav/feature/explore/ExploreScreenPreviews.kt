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
private fun ExploreScreenNewPlayerPreview() {
    val sampleStop = samplePreviewStop()
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop)),
                isCityPreview = true,
                progress = ExploreProgressUiModel(
                    playerLevel = 1,
                    totalXp = 0,
                    xpIntoCurrentLevel = 0,
                    xpNeededForNextLevel = 50,
                    discoveredLocationsCount = 0,
                    trackedNetworkDiscoveredCount = 0,
                    trackedNetworkTotalCount = 106,
                    territoryDiscoveredCount = 0,
                    territoryClaimCount = 8,
                    activeChallenge = ExploreSuggestedChallengeUiModel(
                        id = "challenge-first-journey",
                        title = "Take your first journey",
                        description = "Record or simulate a Helsinki transit journey to begin your map.",
                        currentCount = 0,
                        targetCount = 1,
                        xpReward = 20,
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
private fun ExploreScreenPopulatedPreview() {
    val sampleStop = samplePreviewStop()
    HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(listOf(sampleStop)),
                discoveredLocationIds = setOf(sampleStop.location.id),
                selectedStopId = sampleStop.location.id,
                isCityPreview = true,
                progress = ExploreProgressUiModel(
                    playerLevel = 3,
                    totalXp = 175,
                    xpIntoCurrentLevel = 50,
                    xpNeededForNextLevel = 100,
                    discoveredLocationsCount = 6,
                    trackedNetworkDiscoveredCount = 6,
                    trackedNetworkTotalCount = 106,
                    territoryDiscoveredCount = 4,
                    territoryClaimCount = 8,
                    activeChallenge = ExploreSuggestedChallengeUiModel(
                        id = "challenge-discover-8",
                        title = "Discover 8 transit locations",
                        description = "Expand your personal map to 8 unique stops or stations.",
                        currentCount = 6,
                        targetCount = 8,
                        xpReward = 40,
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
