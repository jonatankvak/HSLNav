package com.proj.hslnav.core.data

import com.proj.hslnav.core.data.catalog.BundledModeStopCatalogAssetSource
import com.proj.hslnav.core.data.nearby.BundledNearbyTransitAssetSource
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.TrackedMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledTransitLocationsTest {
    private val catalogSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined)
    private val nearbyLocations = runBlocking {
        BundledNearbyTransitAssetSource(Dispatchers.Unconfined)
            .getNearbyTransit(latitude = 60.17, longitude = 24.94, radiusMeters = 50_000)
            .items
            .map { it.location }
    }

    @Test
    fun nearbyStopsAndModeStopCatalogsAgreeOnTheSameStop() = runTest {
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
    fun everySimulatedJourneyStopIsInTheCatalogOfItsMode() = runTest {
        BundledSimulatedJourneyAssetSource(Dispatchers.Unconfined).getSimulatedJourneys().forEach { journey ->
            val mode = TrackedMode.entries.first { it.transitMode == journey.mode }
            val catalogById = catalogSource.getCatalogLocations(mode).associateBy { it.id }

            journey.stops.forEach { stop ->
                val discoveredLocation = stop.parentStation ?: stop.location
                assertEquals(discoveredLocation, catalogById[discoveredLocation.id])
            }
        }
    }

    @Test
    fun bundledCatalogEntriesHaveUniqueHslIdsAndValidHelsinkiCoordinates() = runTest {
        TrackedMode.entries.forEach { mode ->
            val locations = catalogSource.getCatalogLocations(mode)
            assertTrue("Expected non-empty catalog for $mode", locations.isNotEmpty())
            assertEquals(
                "Duplicate IDs in bundled $mode catalog",
                locations.size,
                locations.map { it.id }.toSet().size,
            )
            locations.forEach { location ->
                assertTrue("Expected HSL: prefix for ${location.id}", location.id.startsWith("HSL:"))
                assertTrue("Expected non-blank name for ${location.id}", location.name.isNotBlank())
                assertTrue(
                    "Latitude out of Helsinki region for ${location.id}: ${location.position.latitude}",
                    location.position.latitude in 59.9..60.6,
                )
                assertTrue(
                    "Longitude out of Helsinki region for ${location.id}: ${location.position.longitude}",
                    location.position.longitude in 24.3..25.5,
                )
            }
        }
    }
}
