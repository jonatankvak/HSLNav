package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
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

        val mapItems = rawItems.toExploreMapItems { id, _ -> id == "HSL:1000002" }

        assertEquals(listOf("HSL:1000002", "HSL:1020452"), mapItems.map { it.id })
        assertEquals(TransitLocationKind.STATION, mapItems[0].kind)
        assertEquals(setOf(TransitMode.METRO, TransitMode.BUS, TransitMode.TRAM), mapItems[0].modes)
        assertEquals(true, mapItems[0].discovered)
        assertEquals(TransitLocationKind.STOP, mapItems[1].kind)
        assertEquals(false, mapItems[1].discovered)
    }

    @Test
    fun toExploreMapItems_returnsEmptyForEmptyInput() {
        assertEquals(emptyList<Any>(), emptyList<NearbyTransitItem>().toExploreMapItems { _, _ -> false })
    }
}
