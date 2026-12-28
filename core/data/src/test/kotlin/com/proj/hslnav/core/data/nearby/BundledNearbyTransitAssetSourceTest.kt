package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledNearbyTransitAssetSourceTest {

    private val assetSource = BundledNearbyTransitAssetSource(Dispatchers.Unconfined)

    @Test
    fun centralHelsinki_returnsPopulatedRealStopsSortedByDistance() = runTest {
        val data = assetSource.getNearbyTransit(
            latitude = 60.1699,
            longitude = 24.9384,
            radiusMeters = 800,
        )

        assertTrue(data.isOfflineFallback)
        assertTrue("Expected populated central Helsinki stops", data.items.size >= 8)
        assertTrue(
            data.items.any {
                it.location.name == "Rautatientorin metroasema" && it.location.kind == TransitLocationKind.STATION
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
    fun farAwayCoordinates_returnsEmptyListWithinRadius() = runTest {
        val data = assetSource.getNearbyTransit(
            latitude = 37.4220,
            longitude = -122.0841,
            radiusMeters = 800,
        )

        assertTrue(data.isOfflineFallback)
        assertTrue(data.items.isEmpty())
    }
}
