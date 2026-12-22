package com.proj.hslnav.core.data

import com.proj.hslnav.core.data.catalog.BundledModeStopCatalogAssetSource
import com.proj.hslnav.core.data.nearby.BundledNearbyTransitAssetSource
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.TrackedMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledTransitLocationsTest {
    private val catalogSource = BundledModeStopCatalogAssetSource()
    private val nearbyLocations = BundledNearbyTransitAssetSource()
        .getNearbyTransit(latitude = 60.17, longitude = 24.94, radiusMeters = 50_000)
        .items
        .map { it.location }

    @Test
    fun nearbyStopsAndModeStopCatalogsAgreeOnTheSameStop() {
        var sharedStops = 0
        TrackedMode.entries.forEach { mode ->
            val nearbyOfMode = nearbyLocations.filter { mode.transitMode in it.modes }
            catalogSource.getCatalogLocations(mode).forEach { catalogStop ->
                nearbyOfMode.filter { it.id == catalogStop.id || it.name == catalogStop.name }.forEach { nearbyStop ->
                    assertEquals(catalogStop, nearbyStop.copy(modes = catalogStop.modes))
                    sharedStops++
                }
            }
        }
        assertTrue("Expected the two files to share stops", sharedStops > 0)
    }

    @Test
    fun everySimulatedJourneyStopIsInTheCatalogOfItsMode() {
        BundledSimulatedJourneyAssetSource().simulatedJourneys.forEach { journey ->
            val mode = TrackedMode.entries.first { it.transitMode == journey.mode }
            val catalogById = catalogSource.getCatalogLocations(mode).associateBy { it.id }

            journey.stops.forEach { stop ->
                val discoveredLocation = stop.parentStation ?: stop.location
                assertEquals(discoveredLocation, catalogById[discoveredLocation.id])
            }
        }
    }
}
