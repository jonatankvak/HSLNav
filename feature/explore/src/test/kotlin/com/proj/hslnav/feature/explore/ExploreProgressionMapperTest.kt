package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.model.DiscoveredLocation
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalogProgress
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.PlayerLevel
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.SuggestedChallenge
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreProgressionMapperTest {

    @Test
    fun newPlayerProgression_mapsLevelOneZeroXpAndFirstChallenge() {
        val central = sampleTerritory(id = "central-helsinki", targetCount = 3, claimCount = 8)
        val progression = ProgressionEngine.derive(
            journeys = emptyList(),
            territories = listOf(central),
            modeStopCatalogs = emptyList(),
        )

        val uiModel = progression.toExploreProgressUiModel(currentTerritoryId = central.id)

        assertEquals(1, uiModel.playerLevel)
        assertEquals(0, uiModel.totalXp)
        assertEquals(0, uiModel.xpIntoCurrentLevel)
        assertEquals(50, uiModel.xpNeededForNextLevel)
        assertEquals(0f, uiModel.levelProgressFraction, 0.0001f)
        assertEquals(0, uiModel.discoveredLocationsCount)
        assertEquals(0, uiModel.trackedNetworkDiscoveredCount)
        assertEquals(0, uiModel.trackedNetworkTotalCount)
        assertEquals(0, uiModel.territoryDiscoveredCount)
        assertEquals(8, uiModel.territoryClaimCount)
        assertEquals("Take your first journey", uiModel.activeChallenge?.title)
        assertEquals(0, uiModel.activeChallenge?.currentCount)
        assertEquals(1, uiModel.activeChallenge?.targetCount)
        assertEquals(20, uiModel.activeChallenge?.xpReward)
        assertFalse(uiModel.hasCompletedAllChallenges)
        assertTrue(progression.toDiscoveredLocationIds().isEmpty())
    }

    @Test
    fun populatedProgression_mapsMetricsDiscoveriesDeduplicatedNetworkAndAllCompletedFallback() {
        val central = sampleTerritory(id = "central-helsinki", targetCount = 3, claimCount = 8)
        val kamppiStation = TransitLocation(
            id = "HSL:1000002",
            name = "Kamppi",
            position = GeoPoint(60.1689, 24.9317),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO, TransitMode.BUS),
        )
        val completedChallenge = SuggestedChallenge(
            id = "challenge-claim-territory",
            stepOrder = 7,
            title = "Claim a Helsinki territory",
            description = "Reach the full claim target in any territory.",
            xpReward = 75,
            currentCount = 1,
            targetCount = 1,
            isCompleted = true,
        )
        val progression = PlayerProgression(
            journeysCount = 4,
            discoveries = mapOf(
                kamppiStation.id to DiscoveredLocation(
                    location = kamppiStation,
                    firstDiscoveredAtEpochMillis = 1_000L,
                    firstJourneyId = "j-1",
                    visitCount = 2,
                    exactStopIds = setOf("HSL:1020601", "HSL:1020602"),
                    territoryId = central.id,
                ),
            ),
            territoryProgress = listOf(
                TerritoryProgress(
                    territory = central,
                    discoveredLocationIds = setOf(kamppiStation.id),
                    discoveredCount = 1,
                    targetCount = 3,
                    claimCount = 8,
                ),
            ),
            modeProgress = listOf(
                ModeStopCatalogProgress(mode = TrackedMode.METRO, discoveredCount = 1, totalCount = 30),
                ModeStopCatalogProgress(mode = TrackedMode.FERRY, discoveredCount = 0, totalCount = 6),
            ),
            achievements = emptyList(),
            completedChallenges = listOf(completedChallenge),
            activeSuggestedChallenge = null,
            level = PlayerLevel(
                level = 3,
                totalXp = 175,
                currentLevelMinXp = 125,
                nextLevelMinXp = 225,
            ),
            totalXp = 175,
            trackedNetworkDiscoveredCount = 1,
            trackedNetworkTotalCount = 35,
        )

        val uiModel = progression.toExploreProgressUiModel(currentTerritoryId = central.id)
        val discoveredIds = progression.toDiscoveredLocationIds()

        assertEquals(3, uiModel.playerLevel)
        assertEquals(175, uiModel.totalXp)
        assertEquals(50, uiModel.xpIntoCurrentLevel)
        assertEquals(100, uiModel.xpNeededForNextLevel)
        assertEquals(0.5f, uiModel.levelProgressFraction, 0.0001f)
        assertEquals(1, uiModel.discoveredLocationsCount)
        assertEquals(1, uiModel.trackedNetworkDiscoveredCount)
        assertEquals(35, uiModel.trackedNetworkTotalCount)
        assertEquals(1f / 35f, uiModel.explorationProgressFraction, 0.0001f)
        assertEquals(1, uiModel.territoryDiscoveredCount)
        assertEquals(8, uiModel.territoryClaimCount)
        assertNull(uiModel.activeChallenge)
        assertTrue(uiModel.hasCompletedAllChallenges)
        assertEquals(setOf("HSL:1000002", "HSL:1020601", "HSL:1020602"), discoveredIds)

        val state = ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(
                items = listOf(
                    NearbyTransitItem(
                        location = TransitLocation(
                            id = "HSL:1040999",
                            name = "Kamppi platform 9",
                            position = GeoPoint(60.1689, 24.9317),
                            kind = TransitLocationKind.STOP,
                            modes = setOf(TransitMode.BUS),
                        ),
                        walkingDistanceMeters = 80,
                        parentStation = kamppiStation,
                    ),
                    NearbyTransitItem(
                        location = TransitLocation(
                            id = "HSL:1020450",
                            name = "Lasipalatsi",
                            position = GeoPoint(60.1704, 24.9369),
                            kind = TransitLocationKind.STOP,
                            modes = setOf(TransitMode.TRAM),
                        ),
                        walkingDistanceMeters = 150,
                    ),
                ),
            ),
            discoveredLocationIds = discoveredIds,
            selectedStopId = kamppiStation.id,
        )

        assertTrue(state.isSelectedItemDiscovered)
        assertTrue(state.mapItems.first { it.id == kamppiStation.id }.discovered)
        assertFalse(state.mapItems.first { it.id == "HSL:1020450" }.discovered)
        // Materialized collections return stable references across repeated reads.
        assertSame(state.filteredItems, state.filteredItems)
        assertSame(state.mapItems, state.mapItems)
    }

    private fun sampleTerritory(id: String, targetCount: Int, claimCount: Int): Territory = Territory(
        id = id,
        name = "Central Helsinki",
        description = "Central district",
        targetDiscoveryCount = targetCount,
        claimDiscoveryCount = claimCount,
        polygons = listOf(
            TerritoryPolygon(
                exteriorRing = listOf(
                    GeoPoint(60.16, 24.92),
                    GeoPoint(60.18, 24.92),
                    GeoPoint(60.18, 24.96),
                    GeoPoint(60.16, 24.96),
                ),
            ),
        ),
    )
}
