package com.proj.hslnav.core.data

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineNearbyTransitLoaderTest {

    private val loader = OfflineNearbyTransitLoader()

    @Test
    fun centralHelsinki_returnsPopulatedRealStopsSortedByDistance() {
        val data = loader.getNearbyTransit(
            latitude = 60.1699,
            longitude = 24.9384,
            radiusMeters = 800,
        )

        assertTrue(data.isOfflineFallback)
        assertTrue("Expected populated central Helsinki stops", data.items.size >= 8)
        assertTrue(
            data.items.any {
                it.location.name == "Rautatientori" && it.location.kind == TransitLocationKind.STATION
            },
        )
        assertTrue(data.items.any { TransitMode.METRO in it.location.modes })
        assertTrue(data.items.any { TransitMode.TRAM in it.location.modes })
        assertTrue(data.items.any { TransitMode.BUS in it.location.modes })
        assertTrue(data.items.all { it.walkingDistanceMeters <= 800 })
        assertTrue(
            data.items.zipWithNext().all { (first, second) ->
                first.walkingDistanceMeters <= second.walkingDistanceMeters
            },
        )
    }

    @Test
    fun farAwayCoordinates_returnsEmptyListWithinRadius() {
        val data = loader.getNearbyTransit(
            latitude = 37.4220,
            longitude = -122.0841,
            radiusMeters = 800,
        )

        assertTrue(data.isOfflineFallback)
        assertTrue(data.items.isEmpty())
    }
}
