package com.proj.hslnav.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationGroupingTest {
    @Test
    fun collapsesChildStopsAndParentStationIntoSingleStationAndMergesModes() {
        val parentStation = TransitLocation(
            id = "HSL:1000001",
            name = "Rautatientori",
            position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        )
        val rawItems = listOf(
            NearbyTransitItem(location = parentStation, walkingDistanceMeters = 180),
            NearbyTransitItem(
                location = TransitLocation(
                    id = "HSL:1020601",
                    name = "Rautatientori laituri 1",
                    position = GeoPoint(latitude = 60.1710, longitude = 24.9410),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.TRAM),
                ),
                walkingDistanceMeters = 95,
                parentStation = parentStation,
            ),
            NearbyTransitItem(
                location = TransitLocation(
                    id = "HSL:1020602",
                    name = "Rautatientori laituri 2",
                    position = GeoPoint(latitude = 60.1714, longitude = 24.9418),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.COMMUTER_RAIL),
                ),
                walkingDistanceMeters = 130,
                parentStation = parentStation,
            ),
        )

        val grouped = rawItems.groupNearbyByStation()

        assertEquals(1, grouped.size)
        val station = grouped.single()
        assertEquals("HSL:1000001", station.location.id)
        assertEquals("Rautatientori", station.location.name)
        assertEquals(TransitLocationKind.STATION, station.location.kind)
        assertEquals(
            setOf(TransitMode.METRO, TransitMode.TRAM, TransitMode.COMMUTER_RAIL),
            station.location.modes,
        )
        assertEquals(95, station.walkingDistanceMeters)
        assertNull(station.parentStation)
    }

    @Test
    fun dominantTransitModeFollowsHierarchyPrecedence() {
        assertEquals(
            TransitMode.METRO,
            setOf(TransitMode.BUS, TransitMode.TRAM, TransitMode.METRO).dominantTransitMode(),
        )
        assertEquals(
            TransitMode.COMMUTER_RAIL,
            setOf(TransitMode.BUS, TransitMode.TRAM, TransitMode.COMMUTER_RAIL).dominantTransitMode(),
        )
        assertEquals(TransitMode.FERRY, setOf(TransitMode.BUS, TransitMode.FERRY).dominantTransitMode())
        assertEquals(TransitMode.TRAM, setOf(TransitMode.BUS, TransitMode.TRAM).dominantTransitMode())
        assertEquals(TransitMode.BUS, setOf(TransitMode.BUS).dominantTransitMode())
        assertEquals(TransitMode.OTHER, emptySet<TransitMode>().dominantTransitMode())
    }
}
