package com.proj.hslnav.core.testing

import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import com.proj.hslnav.core.testing.fixtures.sampleModeStopCatalog
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTestingFakesAndFixturesTest {

    @Test
    fun fakeJourneyRepository_savesQueriesAndResetsJourneys() = runTest {
        val repository = FakeJourneyRepository()
        val metroJourney = sampleSimulatedMetroJourney()

        assertTrue(repository.saveAcceptedJourney(metroJourney).isSuccess)
        assertTrue(repository.saveAcceptedJourney(metroJourney).isFailure)
        assertEquals(metroJourney, repository.getJourneyById(metroJourney.id))
        assertEquals(listOf(metroJourney), repository.observeJourneys().first())
        assertEquals(listOf(metroJourney), repository.savedJourneys)

        assertTrue(repository.resetAllJourneys().isSuccess)
        assertEquals(1, repository.resetCallCount)
        assertTrue(repository.getJourneys().isEmpty())
    }

    @Test
    fun fakeProgressionRepository_emitsProgressionAndSummarizesJourneyRewards() = runTest {
        val populated = samplePopulatedPlayerProgression()
        val repository = FakeProgressionRepository()

        assertEquals(0, repository.getCurrentProgression().journeysCount)
        repository.setProgression(populated)
        assertEquals(1, repository.observeProgression().first().journeysCount)
        assertEquals(2, repository.getCurrentProgression().discoveredLocationCount)

        val tramJourney = sampleLiveTramJourney()
        val summary = repository.summarizeJourneyRewards(tramJourney)
        assertEquals(tramJourney.id, summary.journeyId)
        assertEquals(listOf(tramJourney), repository.summarizedJourneys)
        assertEquals(2, summary.newlyDiscoveredLocations.size)
    }

    @Test
    fun fakeModeStopCatalogRepository_servesCatalogsAndRecordsRequests() = runTest {
        val metroCatalog = sampleModeStopCatalog(mode = TrackedMode.METRO)
        val repository = FakeModeStopCatalogRepository(listOf(metroCatalog))

        val loaded = repository.getModeStopCatalog(TrackedMode.METRO, forceRefresh = true)
        assertEquals(metroCatalog, loaded.getOrThrow())
        assertTrue(repository.getModeStopCatalog(TrackedMode.FERRY).isFailure)
        assertEquals(2, repository.catalogRequests.size)
        assertTrue(repository.catalogRequests.first().forceRefresh)

        val refreshed = repository.refreshAllModeStopCatalogs(forceRefresh = true)
        assertEquals(listOf(metroCatalog), refreshed.getOrThrow())
        assertEquals(listOf(true), repository.refreshAllCalls)
    }

    @Test
    fun fakeNearbyTransitRepository_drainsQueuedResponsesThenFallsBackToDefault() = runTest {
        val items = sampleCentralHelsinkiNearbyItems()
        val error = IllegalStateException("network down")
        val repository = FakeNearbyTransitRepository(
            defaultResponse = Result.success(NearbyTransitData(items)),
            queuedResponses = listOf(Result.failure(error)),
        )

        val first = repository.getNearbyTransit(60.1712, 24.9414, 1000, forceRefresh = false)
        val second = repository.getNearbyTransit(60.1712, 24.9414, 1000, forceRefresh = true)

        assertTrue(first.isFailure)
        assertEquals(2, second.getOrThrow().items.size)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun fakeTerritoryRepository_matchesSampleHelsinkiTerritories() {
        val repository = FakeTerritoryRepository(sampleHelsinkiTerritories())

        assertEquals("central", repository.findTerritory(HelsinkiTestCoordinates.Rautatientori)?.id)
        assertEquals("kallio", repository.findTerritory(HelsinkiTestCoordinates.Kallio)?.id)
        assertNull(repository.findTerritory(HelsinkiTestCoordinates.OutsideHslServiceArea))
    }
}
