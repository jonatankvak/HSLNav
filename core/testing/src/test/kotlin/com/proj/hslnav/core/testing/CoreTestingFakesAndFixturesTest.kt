package com.proj.hslnav.core.testing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitDataFreshness
import com.proj.hslnav.core.testing.fakes.FakeDataAttributionRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import com.proj.hslnav.core.testing.fixtures.lasipalatsiStop
import com.proj.hslnav.core.testing.fixtures.rautatientoriStation
import com.proj.hslnav.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import com.proj.hslnav.core.testing.fixtures.sampleJourney
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import com.proj.hslnav.core.testing.fixtures.sampleMetroJourney
import com.proj.hslnav.core.testing.fixtures.sampleModeStopCatalog
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTestingFakesAndFixturesTest {

    @Test
    fun fakeProgressionRepository_derivesEverythingFromTheSameJourneys() = runTest {
        val metroJourney = sampleMetroJourney(id = "metro-1", startedAtEpochMillis = 10_000L)
        val tramJourney = sampleLiveTramJourney(id = "tram-2", startedAtEpochMillis = 30_000L)
        val repository = FakeProgressionRepository(initialJourneys = listOf(metroJourney))
        assertEquals(2, repository.observeProgression().first().discoveredLocationCount)
        assertNull(repository.getJourneyReveal(tramJourney.id))

        repository.setJourneys(listOf(tramJourney, metroJourney))

        val progression = repository.observeProgression().first()
        assertEquals(2, progression.journeysCount)
        assertEquals(3, progression.discoveredLocationCount)
        assertEquals(listOf(tramJourney, metroJourney), repository.observeJourneyHistory().first().map { it.journey })

        // Rautatientori was already discovered in metroJourney; only Lasipalatsi is new.
        val tramReveal = checkNotNull(repository.getJourneyReveal(tramJourney.id))
        assertEquals(tramJourney, tramReveal.journey)
        assertEquals(listOf(lasipalatsiStop().id), tramReveal.rewards.newlyDiscoveredLocations.map { it.id })
        assertEquals(listOf(rautatientoriStation().id), tramReveal.rewards.repeatVisitLocations.map { it.id })

        // The later tramJourney does not count for metroJourney.
        val metroRewards = checkNotNull(repository.getJourneyReveal(metroJourney.id)).rewards
        assertTrue(metroRewards.repeatVisitLocations.isEmpty())
        assertEquals(progression.totalXp, metroRewards.totalXpEarned + tramReveal.rewards.totalXpEarned)
    }

    @Test
    fun fakeProgressionRepository_resetClearsJourneysAndExplicitProgressionUnlessItFails() = runTest {
        val populated = samplePopulatedPlayerProgression()
        val repository = FakeProgressionRepository(initialJourneys = listOf(sampleMetroJourney()))
        repository.setProgression(populated)
        assertEquals(populated, repository.observeProgression().first())

        val resetError = IllegalStateException("db locked")
        repository.resetFailure = resetError
        assertSame(resetError, repository.resetAllProgress().exceptionOrNull())
        assertEquals(populated, repository.observeProgression().first())
        assertEquals(1, repository.observeJourneyHistory().first().size)

        repository.resetFailure = null
        assertTrue(repository.resetAllProgress().isSuccess)
        assertEquals(0, repository.observeProgression().first().totalXp)
        assertTrue(repository.observeJourneyHistory().first().isEmpty())
    }

    @Test
    fun fakeModeStopCatalogRepository_servesCatalogsRecordsRequestsAndInjectsFailures() = runTest {
        val metroCatalog = sampleModeStopCatalog(mode = TrackedMode.METRO)
        val repository = FakeModeStopCatalogRepository(listOf(metroCatalog))

        val loaded = repository.getModeStopCatalog(TrackedMode.METRO, forceRefresh = true)
        assertEquals(metroCatalog, loaded.getOrThrow())
        assertTrue(repository.getModeStopCatalog(TrackedMode.FERRY).isFailure)
        assertEquals(2, repository.catalogRequests.size)
        assertTrue(repository.catalogRequests.first().forceRefresh)

        val catalogError = IllegalStateException("catalog unavailable")
        repository.catalogFailure = catalogError
        assertSame(
            catalogError,
            repository.getModeStopCatalog(TrackedMode.METRO).exceptionOrNull(),
        )
        repository.catalogFailure = null

        val refreshError = IllegalStateException("refresh failed")
        repository.refreshFailure = refreshError
        assertSame(
            refreshError,
            repository.refreshAllModeStopCatalogs(forceRefresh = true).exceptionOrNull(),
        )
        repository.refreshFailure = null

        val refreshed = repository.refreshAllModeStopCatalogs(forceRefresh = false)
        assertEquals(listOf(metroCatalog), refreshed.getOrThrow())
        assertEquals(listOf(true, false), repository.refreshAllCalls)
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

        assertSame(error, first.exceptionOrNull())
        assertEquals(2, second.getOrThrow().items.size)
        assertEquals(listOf(false, true), repository.forceRefreshCalls)
    }

    @Test
    fun fakeTerritoryRepository_matchesSampleHelsinkiTerritories() = runTest {
        val repository = FakeTerritoryRepository(sampleHelsinkiTerritories())

        assertEquals("central", repository.locateInServiceArea(HelsinkiTestCoordinates.Rautatientori)?.territory?.id)
        assertEquals("kallio", repository.locateInServiceArea(HelsinkiTestCoordinates.Kallio)?.territory?.id)
        assertNull(repository.locateInServiceArea(HelsinkiTestCoordinates.OutsideHslServiceArea))

        repository.setTerritories(emptyList())
        val betweenTerritories = repository.locateInServiceArea(HelsinkiTestCoordinates.Rautatientori)
        assertEquals(HelsinkiTestCoordinates.Rautatientori, betweenTerritories?.position)
        assertNull(betweenTerritories?.territory)
    }

    @Test
    fun sampleJourney_anchorsDefaultStopsAndPathToCustomStartTime() {
        val startEpochMillis = 50_000L
        val journey = sampleJourney(id = "j2", startedAtEpochMillis = startEpochMillis)

        assertEquals("j2", journey.id)
        assertEquals(startEpochMillis, journey.startedAtEpochMillis)
        assertTrue(journey.finishedAtEpochMillis > journey.startedAtEpochMillis)
        assertTrue(journey.visitedStops.isNotEmpty())
        assertTrue(journey.visitedStops.all { it.visitedAtEpochMillis >= startEpochMillis })
        assertEquals(
            journey.visitedStops.map { it.visitedAtEpochMillis }.sorted(),
            journey.visitedStops.map { it.visitedAtEpochMillis },
        )
        assertEquals(
            journey.visitedStops.map { it.visitedAtEpochMillis },
            journey.path.map { it.recordedAtEpochMillis },
        )
    }

    @Test
    fun fakeLocationRepository_emitsConfiguredStatesAndCountsRefreshes() = runTest {
        val repository = FakeLocationRepository()
        assertEquals(LocationState.Locating, repository.observeLocation().first())

        repository.setState(LocationState.PermissionRequired)
        repository.refresh()

        assertEquals(LocationState.PermissionRequired, repository.observeLocation().first())
        assertEquals(1, repository.refreshCallCount)
    }

    @Test
    fun fakeDataAttributionRepository_emitsInitialAndUpdatedFreshness() = runTest {
        val repository = FakeDataAttributionRepository()
        assertEquals(TransitDataFreshness(), repository.observeTransitDataFreshness().first())

        val updated = TransitDataFreshness(
            latestTransitDataReceivedAtEpochMillis = 1_798_320_000_000L,
            modeStopCatalogReceivedAtEpochMillis = 1_798_320_000_000L,
        )
        repository.setFreshness(updated)
        assertEquals(updated, repository.observeTransitDataFreshness().first())
    }

    @Test
    fun fakeOngoingJourneyRepository_enforcesPhaseGuardsWhileCountingCalls() = runTest {
        val repository = FakeOngoingJourneyRepository()
        repository.finish()
        repository.dismiss()
        assertEquals(OngoingJourneyState.None, repository.state.value)
        assertEquals(1, repository.finishCount)
        assertEquals(1, repository.dismissCount)

        repository.start().getOrThrow()
        val started = checkNotNull(repository.state.value.journeyOrNull)
        assertEquals(OngoingJourneyPhase.Tracking(), started.phase)
        repository.dismiss()
        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Tracking)

        repository.finish()
        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Verifying)
        repository.finish()
        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Verifying)

        val ended = OngoingJourney(
            id = "ended-1",
            startedAtEpochMillis = 1_000L,
            phase = OngoingJourneyPhase.Ended.NothingVerified(finishedAtEpochMillis = 2_000L),
        )
        repository.setState(OngoingJourneyState.Active(ended))
        repository.start().getOrThrow()
        assertTrue(repository.state.value.journeyOrNull?.phase is OngoingJourneyPhase.Tracking)

        repository.setState(OngoingJourneyState.Active(ended))
        repository.dismiss()
        assertEquals(OngoingJourneyState.None, repository.state.value)
    }
}
