package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreMapItemsTest {
    @Test
    fun toExploreMapItems_groupsChildStopsUnderParentStationEvenWhenStationIsNotReturnedDirectly() {
        val kamppiStation = TransitLocation(
            id = "HSL:1000002",
            name = "Kamppi",
            position = GeoPoint(latitude = 60.1689, longitude = 24.9317),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        )
        val standaloneStop = NearbyTransitItem(
            location = TransitLocation(
                id = "HSL:1020452",
                name = "Lasipalatsi",
                position = GeoPoint(latitude = 60.1700, longitude = 24.9367),
                kind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.TRAM),
            ),
            walkingDistanceMeters = 210,
        )
        val rawItems = listOf(
            standaloneStop,
            NearbyTransitItem(
                location = TransitLocation(
                    id = "HSL:1040201",
                    name = "Kamppi (M) laituri 1",
                    position = GeoPoint(latitude = 60.1690, longitude = 24.9315),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.BUS),
                ),
                walkingDistanceMeters = 140,
                parentStation = kamppiStation,
            ),
            NearbyTransitItem(
                location = TransitLocation(
                    id = "HSL:1040202",
                    name = "Kamppi (M) laituri 2",
                    position = GeoPoint(latitude = 60.1688, longitude = 24.9319),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.TRAM),
                ),
                walkingDistanceMeters = 160,
                parentStation = kamppiStation,
            ),
        )

        val mapItems = rawItems.toExploreMapItems(discoveredLocationIds = setOf("HSL:1000002"))

        assertEquals(listOf("HSL:1000002", "HSL:1020452"), mapItems.map { it.id })
        assertEquals(TransitLocationKind.STATION, mapItems[0].kind)
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS, TransitMode.TRAM), mapItems[0].modes)
        assertTrue(mapItems[0].discovered)
        assertEquals(TransitLocationKind.STOP, mapItems[1].kind)
        assertFalse(mapItems[1].discovered)
    }

    @Test
    fun toExploreMapItems_returnsEmptyForEmptyInput() {
        assertEquals(
            emptyList<Any>(),
            emptyList<NearbyTransitItem>().toExploreMapItems(discoveredLocationIds = emptySet()),
        )
    }

    @Test
    fun toExploreJourneyTrails_mapsValidPathsAndSkipsJourneysWithFewerThanTwoPoints() {
        val pointA = GeoPoint(latitude = 60.1689, longitude = 24.9317)
        val pointB = GeoPoint(latitude = 60.1712, longitude = 24.9414)
        val pointC = GeoPoint(latitude = 60.1795, longitude = 24.9506)
        val journeys = listOf(
            sampleJourney(id = "j-empty", points = emptyList()),
            sampleJourney(id = "j-single", points = listOf(pointA)),
            sampleJourney(id = "j-valid", points = listOf(pointA, pointB, pointC)),
        )

        val trails = journeys.toExploreJourneyTrails()

        assertEquals(1, trails.size)
        assertEquals("j-valid", trails.single().id)
        assertEquals(listOf(pointA, pointB, pointC), trails.single().points)
        assertFalse(trails.single().isActive)
    }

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

    private fun sampleJourney(id: String, points: List<GeoPoint>): Journey = Journey(
        id = id,
        title = "Journey $id",
        source = JourneySource.SIMULATED,
        startedAtEpochMillis = 1_000L,
        finishedAtEpochMillis = 2_000L,
        visitedStops = emptyList(),
        path = points.mapIndexed { index, point ->
            JourneyPathPoint(position = point, recordedAtEpochMillis = 1_000L + index * 100L)
        },
    )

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
