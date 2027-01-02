package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.PlayerLocationStatus
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.LocalReducedMotionEnabled
import com.helstop.core.location.LocationState
import com.helstop.core.maps.JourneyMapData
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.PlayerLevel
import com.helstop.core.model.SuggestedChallenge
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenNewPlayerPreview() {
    val sampleStop = samplePreviewStop()
    PreviewExplore(
        ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(),
            stops = ExploreStops(listOf(sampleStop)),
            currentTerritory = ExploreCurrentTerritory(discoveredCount = 0, milestoneCount = 3, claimCount = 8),
            progression = NewPlayerProgression.copy(
                trackedNetworkDiscoveredCount = 0,
                trackedNetworkTotalCount = 106,
            ),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Preview(showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ExploreScreenPopulatedPreview() {
    val sampleStop = samplePreviewStop()
    PreviewExplore(
        ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(),
            stops = ExploreStops(listOf(sampleStop), discoveryTimes = mapOf(sampleStop.location.id to 0L)),
            selectedStopId = sampleStop.location.id,
            currentTerritory = ExploreCurrentTerritory(discoveredCount = 4, milestoneCount = 3, claimCount = 8),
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
                    title = "Discover 8 stops",
                    description = "Expand your personal map to 8 unique stops or stations.",
                    xpReward = 40,
                    currentCount = 6,
                    targetCount = 8,
                    isCompleted = false,
                ),
            ),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenLoadingPreview() {
    PreviewExplore(
        ExploreUiState(nearbyTransitState = NearbyTransitUiState.Loading),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenErrorPreview() {
    PreviewExplore(
        ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Error(isInternetProblem = true),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Preview(showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ExploreScreenPhoneFullPreview() {
    PreviewExplore(ExploreUiState(startNotice = ExploreNotice.PHONE_FULL))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenOutsideHslAreaPreview() {
    val lahti = LocationState.Fix(GeoPoint(60.9827, 25.6615), accuracyMeters = 5f, timestampMillis = 0L)
    PreviewExplore(ExploreUiState(locationState = lahti))
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun ExploreScreenOngoingJourneyPreview() {
    PreviewExplore(
        ExploreUiState(
            ongoingJourney = OngoingJourney(
                id = "preview",
                startedAtEpochMillis = System.currentTimeMillis() - 768_000L,
                phase = OngoingJourneyPhase.Tracking(),
                location = PlayerLocationStatus.AVAILABLE,
            ),
        ),
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Preview(showBackground = true, widthDp = 360, heightDp = 800, fontScale = 1.6f)
@Composable
private fun ExploreScreenRewardsPreview() {
    val rewards = ExploreRewardsUiState.Ready(
        journeyId = "preview-rewards",
        title = "Level 4!",
        subtitle = "3 new stops · tram 3",
        baseXp = 30,
        totalXp = 95,
        rows = listOf(
            ExploreRewardRow(
                id = "t-kallio",
                kind = ExploreRewardRowKind.TERRITORY_EXPLORED,
                title = "Kallio & Sörnäinen",
                subtitle = "Territory explored",
                xp = 25,
            ),
            ExploreRewardRow(
                id = "c-8",
                kind = ExploreRewardRowKind.CHALLENGE,
                title = "Discover 8 stops",
                subtitle = "Challenge done",
                xp = 40,
            ),
        ),
        previousLevel = PlayerLevel(level = 3, totalXp = 160, currentLevelMinXp = 125, nextLevelMinXp = 225),
        newLevel = PlayerLevel(level = 4, totalXp = 255, currentLevelMinXp = 225, nextLevelMinXp = 350),
        leveledUp = true,
        hasCelebration = true,
        featuredTerritory = ExploreRewardTerritory(
            id = "kallio",
            name = "Kallio & Sörnäinen",
            previousDiscoveredCount = 1,
            newDiscoveredCount = 3,
            milestoneCount = 2,
            claimCount = 5,
        ),
        preJourneyTerritories = emptyList(),
        highlightedTerritories = emptyList(),
        mapData = JourneyMapData(JourneyTrail("preview", emptyList()), emptyList(), emptyList()),
        newStopCount = 3,
    )
    HelStopTheme {
        CompositionLocalProvider(LocalReducedMotionEnabled provides true) {
            ExploreScreen(uiState = ExploreUiState(rewards = rewards), onEvent = {}) { _, _ ->
                Box(modifier = Modifier.fillMaxSize().background(HelStopTheme.colors.canvas))
            }
        }
    }
}

@Composable
private fun PreviewExplore(uiState: ExploreUiState) {
    HelStopTheme {
        ExploreScreen(uiState = uiState, onEvent = {}) { _, _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HelStopTheme.colors.canvas),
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
