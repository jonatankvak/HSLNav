package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.model.DiscoveredLocation
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.testing.fixtures.kamppiStation
import com.proj.hslnav.core.testing.fixtures.lasipalatsiStop
import com.proj.hslnav.core.testing.fixtures.pasilaStation
import com.proj.hslnav.core.testing.fixtures.rautatientoriStation
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleNearbyTransitItem
import com.proj.hslnav.core.testing.fixtures.sampleTransitLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreStopsTest {
    private val nearbyItems = sampleCentralHelsinkiNearbyItems()

    @Test
    fun listSelectionAndMap_agreeOnWhatIsDiscovered() {
        val stops = ExploreStops(nearbyItems, discoveredLocationIds = setOf(rautatientoriStation().id))
        val expected = mapOf(rautatientoriStation().id to true, lasipalatsiStop().id to false)

        assertEquals(expected, stops.nearby.associate { it.item.location.id to it.discovered })
        assertEquals(expected, stops.mapItems.associate { it.id to it.discovered })
        expected.forEach { (id, discovered) ->
            assertEquals(discovered, ExploreUiState(stops = stops, selectedStopId = id).selectedStop?.discovered)
        }
        assertTrue(stops.mapItems.none { it.newlyDiscovered })
    }

    @Test
    fun visitedStopWithoutKnownStation_isStillDiscovered() {
        val platform = sampleTransitLocation(id = "HSL:1020601", name = "Kamppi platform 1")
        val progression = NewPlayerProgression.copy(
            discoveries = mapOf(
                kamppiStation().id to DiscoveredLocation(
                    location = kamppiStation(),
                    firstDiscoveredAtEpochMillis = 1_000L,
                    firstJourneyId = "j-1",
                    visitCount = 1,
                    exactStopIds = setOf(platform.id),
                    territoryId = null,
                ),
            ),
        )

        val stops = ExploreStops(
            visibleItems = listOf(sampleNearbyTransitItem(kamppiStation()), sampleNearbyTransitItem(platform)),
            discoveredLocationIds = progression.toDiscoveredLocationIds(),
        )

        assertTrue(stops.nearby.all(ExploreStop::discovered))
    }

    @Test
    fun passedStops_lightUpOnTheMapOnly() {
        val stops = ExploreStops(
            visibleItems = nearbyItems,
            passedStops = listOf(
                VehicleTripStop(sampleTransitLocation(id = "HSL:platform"), parentStation = rautatientoriStation()),
                VehicleTripStop(pasilaStation(), parentStation = null),
            ),
        )

        assertTrue(stops.nearby.none(ExploreStop::discovered))
        assertEquals(
            listOf(rautatientoriStation().id, lasipalatsiStop().id, pasilaStation().id),
            stops.mapItems.map { it.id },
        )
        assertEquals(listOf(true, false, true), stops.mapItems.map { it.discovered })
        assertEquals(listOf(true, false, true), stops.mapItems.map { it.newlyDiscovered })
    }

    @Test
    fun updatingWithEqualInputs_keepsTheSameInstance() {
        val discovered = setOf(rautatientoriStation().id)
        val stops = ExploreStops(nearbyItems, discovered)

        assertSame(stops, stops.updated(sampleCentralHelsinkiNearbyItems(), discovered.toSet(), emptyList()))
        assertNotEquals(stops, stops.updated(nearbyItems, emptySet(), emptyList()))
    }
}
