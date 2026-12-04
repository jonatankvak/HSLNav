package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExploreMapItemMapperTest {

    private val mapper = ExploreMapItemMapper()

    @Test
    fun rollUpNearbyItems_collapsesChildStopsAndParentStationIntoSingleCanonicalStation() {
        val parentStation = TransitLocation(
            id = "HSL:1000001",
            name = "Rautatientori",
            position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        )
        val rawItems = listOf(
            NearbyTransitItem(
                location = parentStation,
                walkingDistanceMeters = 180,
            ),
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
                    modes = setOf(TransitMode.BUS),
                ),
                walkingDistanceMeters = 130,
                parentStation = parentStation,
            ),
        )

        val rolled = mapper.rollUpNearbyItems(rawItems)

        assertEquals(1, rolled.size)
        val station = rolled.single()
        assertEquals("HSL:1000001", station.location.id)
        assertEquals("Rautatientori", station.location.name)
        assertEquals(TransitLocationKind.STATION, station.location.kind)
        assertEquals(setOf(TransitMode.METRO, TransitMode.TRAM, TransitMode.BUS), station.location.modes)
        assertEquals(95, station.walkingDistanceMeters)
        assertNull(station.parentStation)
    }

    @Test
    fun rollUpNearbyItems_rollsUpChildStopsEvenWhenParentStationIsNotReturnedDirectly() {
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

        val mapItems = mapper.toMapItems(rawItems) { id, _ -> id == "HSL:1000002" }

        assertEquals(listOf("HSL:1000002", "HSL:1020452"), mapItems.map { it.id })
        assertEquals(TransitLocationKind.STATION, mapItems[0].kind)
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS, TransitMode.TRAM), mapItems[0].modes)
        assertEquals(true, mapItems[0].discovered)
        assertEquals(TransitLocationKind.STOP, mapItems[1].kind)
        assertEquals(false, mapItems[1].discovered)
    }

    @Test
    fun toMapItems_returnsEmptyForEmptyInput() {
        assertEquals(emptyList<Any>(), mapper.toMapItems(emptyList()) { _, _ -> false })
    }
}
