package com.proj.hslnav.core.model

import org.junit.Assert.assertEquals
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
        val platforms = listOf(TransitMode.TRAM, TransitMode.COMMUTER_RAIL).mapIndexed { index, mode ->
            TransitLocation(
                id = "HSL:102060$index",
                name = "Rautatientori laituri $index",
                position = GeoPoint(latitude = 60.1710, longitude = 24.9410),
                kind = TransitLocationKind.STOP,
                modes = setOf(mode),
            )
        }

        val grouped = (platforms + parentStation).groupByStation(
            locationOf = { it },
            parentStationOf = { location -> parentStation.takeIf { location in platforms } },
        ).single()

        assertEquals(
            parentStation.copy(modes = setOf(TransitMode.METRO, TransitMode.TRAM, TransitMode.COMMUTER_RAIL)),
            grouped.location,
        )
        assertEquals(platforms + parentStation, grouped.sourceItems)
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
