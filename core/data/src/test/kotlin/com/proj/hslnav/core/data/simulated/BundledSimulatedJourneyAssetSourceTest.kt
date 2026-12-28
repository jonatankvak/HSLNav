package com.proj.hslnav.core.data.simulated

import com.proj.hslnav.core.model.SimulatedJourneyStop
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledSimulatedJourneyAssetSourceTest {

    private val simulatedJourneys = runBlocking {
        BundledSimulatedJourneyAssetSource(Dispatchers.Unconfined).getSimulatedJourneys()
    }

    @Test
    fun offersOneCuratedJourneyPerTrackedMode() {
        assertEquals(
            listOf(TransitMode.METRO, TransitMode.TRAM, TransitMode.FERRY, TransitMode.COMMUTER_RAIL),
            simulatedJourneys.map { it.mode },
        )
        assertEquals(4, simulatedJourneys.distinctBy { it.id }.size)
    }

    @Test
    fun stopsAreReachedInOrderFromTheFirstPathPointToTheLast() {
        simulatedJourneys.forEach { journey ->
            val pathIndices = journey.stops.map(SimulatedJourneyStop::pathIndex)

            assertEquals(0, pathIndices.first())
            assertEquals(journey.path.lastIndex, pathIndices.last())
            assertEquals(pathIndices.sorted().distinct(), pathIndices)
        }
    }

    @Test
    fun stopsUseHslIdsAndUniqueTransitLocations() {
        simulatedJourneys.forEach { journey ->
            val locationIds = journey.stops.map { (it.parentStation ?: it.location).id }

            assertTrue(locationIds.all { it.matches(Regex("HSL:\\d{7}")) })
            assertEquals(locationIds.distinct(), locationIds)
        }
    }
}
