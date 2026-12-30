package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import com.proj.hslnav.core.model.TerritoryProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreMapOverlaysTest {
    @Test
    fun territoryProgress_mapsUnclaimedInProgressAndClaimedStatuses() {
        val territory = sampleTerritory(id = "central-helsinki", targetCount = 3, claimCount = 8)

        val unclaimed = TerritoryProgress(
            territory = territory,
            discoveredLocationIds = emptySet(),
            discoveredCount = 0,
            targetCount = 3,
            claimCount = 8,
        ).toExploreTerritoryOverlay()
        val inProgress = TerritoryProgress(
            territory = territory,
            discoveredLocationIds = setOf("HSL:1", "HSL:2"),
            discoveredCount = 2,
            targetCount = 3,
            claimCount = 8,
        ).toExploreTerritoryOverlay()
        val milestoneReachedNotClaimed = TerritoryProgress(
            territory = territory,
            discoveredLocationIds = setOf("HSL:1", "HSL:2", "HSL:3"),
            discoveredCount = 3,
            targetCount = 3,
            claimCount = 8,
        ).toExploreTerritoryOverlay()
        val claimed = TerritoryProgress(
            territory = territory,
            discoveredLocationIds = (1..8).map { "HSL:$it" }.toSet(),
            discoveredCount = 8,
            targetCount = 3,
            claimCount = 8,
        ).toExploreTerritoryOverlay()

        assertEquals(TerritoryOverlayStatus.UNCLAIMED, unclaimed.status)
        assertEquals(TerritoryOverlayStatus.IN_PROGRESS, inProgress.status)
        assertEquals(TerritoryOverlayStatus.IN_PROGRESS, milestoneReachedNotClaimed.status)
        assertEquals(TerritoryOverlayStatus.CLAIMED, claimed.status)
        assertEquals(TerritoryOverlayStatus.UNCLAIMED, territory.toUnclaimedTerritoryOverlay().status)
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
