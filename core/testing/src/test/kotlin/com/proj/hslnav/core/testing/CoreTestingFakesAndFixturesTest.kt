package com.proj.hslnav.core.testing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.PlayerLevel
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitDataFreshness
import com.proj.hslnav.core.testing.fakes.FakeDataAttributionRepository
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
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
    fun fakeJourneyRepository_sortsChronologicallyRejectsDuplicatesAndSupportsFailures() = runTest {
        val lateJourney = sampleJourney(id = "j-late", startedAtEpochMillis = 40_000L)
        val earlyJourneyB = sampleJourney(id = "j-b", startedAtEpochMillis = 10_000L)
        val earlyJourneyA = sampleJourney(id = "j-a", startedAtEpochMillis = 10_000L)
        val middleJourney = sampleJourney(id = "j-mid", startedAtEpochMillis = 25_000L)

        val repository = FakeJourneyRepository(listOf(lateJourney, earlyJourneyB))
        assertEquals(listOf("j-b", "j-late"), repository.getJourneys().map { it.id })

        assertTrue(repository.saveAcceptedJourney(earlyJourneyA).isSuccess)
        assertTrue(repository.saveAcceptedJourney(middleJourney).isSuccess)
        assertEquals(
            listOf("j-a", "j-b", "j-mid", "j-late"),
            repository.observeJourneys().first().map { it.id },
        )
        assertEquals(listOf(earlyJourneyA, middleJourney), repository.savedJourneys)

        // Duplicate ID is rejected without mutating stored journeys
        assertTrue(repository.saveAcceptedJourney(earlyJourneyA).isFailure)
        assertEquals(4, repository.getJourneys().size)

        // setJourneys re-sorts chronologically
        repository.setJourneys(listOf(lateJourney, earlyJourneyA))
        assertEquals(listOf("j-a", "j-late"), repository.getJourneys().map { it.id })

        // Injected save and reset failures propagate without mutating state
        val saveError = IllegalStateException("disk full")
        repository.saveFailure = saveError
        val failedSave = repository.saveAcceptedJourney(middleJourney)
        assertSame(saveError, failedSave.exceptionOrNull())
        assertEquals(2, repository.getJourneys().size)
        repository.saveFailure = null

        val resetError = IllegalStateException("db locked")
        repository.resetFailure = resetError
        val failedReset = repository.resetAllJourneys()
        assertSame(resetError, failedReset.exceptionOrNull())
        assertEquals(1, repository.resetCallCount)
        assertEquals(2, repository.getJourneys().size)
        repository.resetFailure = null

        assertTrue(repository.resetAllJourneys().isSuccess)
        assertEquals(2, repository.resetCallCount)
        assertTrue(repository.getJourneys().isEmpty())
    }

    @Test
    fun fakeProgressionRepository_deduplicatesRepeatVisitsIsIdempotentPreAndPostSaveAndSupportsOverride() =
        runTest {
            val metroJourney = sampleMetroJourney(id = "metro-1", startedAtEpochMillis = 10_000L)
            val tramJourney = sampleLiveTramJourney(id = "tram-2", startedAtEpochMillis = 30_000L)
            val repository = FakeProgressionRepository(initialJourneys = listOf(metroJourney))

            assertEquals(1, repository.getCurrentProgression().journeysCount)
            assertEquals(2, repository.observeProgression().first().discoveredLocationCount)

            // Pre-save preview: Rautatientori was discovered in metroJourney; only Lasipalatsi is new
            val preSaveSummary = repository.summarizeJourneyRewards(tramJourney)
            assertEquals(tramJourney.id, preSaveSummary.journeyId)
            assertEquals(listOf(lasipalatsiStop().id), preSaveSummary.newlyDiscoveredLocations.map { it.id })
            assertEquals(listOf(rautatientoriStation().id), preSaveSummary.repeatVisitLocations.map { it.id })

            // Post-save reveal: summarizing again after persisting tramJourney is idempotent
            repository.setJourneys(listOf(metroJourney, tramJourney))
            assertEquals(2, repository.getCurrentProgression().journeysCount)
            assertEquals(3, repository.getCurrentProgression().discoveredLocationCount)

            val postSaveSummary = repository.summarizeJourneyRewards(tramJourney)
            assertEquals(preSaveSummary, postSaveSummary)
            assertEquals(listOf(tramJourney, tramJourney), repository.summarizedJourneys)

            // Explicit progression override still works
            val populated = samplePopulatedPlayerProgression()
            repository.setProgression(populated)
            assertEquals(populated, repository.getCurrentProgression())

            // Custom rewardSummaryProvider takes precedence when configured
            val customSummary = JourneyRewardSummary(
                journeyId = tramJourney.id,
                newlyDiscoveredLocations = emptyList(),
                repeatVisitLocations = emptyList(),
                updatedTerritories = emptyList(),
                newlyUnlockedAchievements = emptyList(),
                completedChallenges = emptyList(),
                nextSuggestedChallenge = null,
                discoveryXp = 0,
                repeatJourneyXp = 5,
                achievementXp = 0,
                challengeXp = 0,
                totalXpEarned = 5,
                previousLevel = PlayerLevel(1, 0, 0, 50),
                newLevel = PlayerLevel(1, 5, 0, 50),
            )
            repository.rewardSummaryProvider = { customSummary }
            assertSame(customSummary, repository.summarizeJourneyRewards(tramJourney))
        }

    @Test
    fun fakeProgressionRepository_summarizeJourneyRewardsExcludesLaterJourneys() = runTest {
        val earlierMetroJourney = sampleMetroJourney(id = "metro-1", startedAtEpochMillis = 10_000L)
        val laterTramJourney = sampleLiveTramJourney(id = "tram-2", startedAtEpochMillis = 30_000L)
        val repository = FakeProgressionRepository(initialJourneys = listOf(earlierMetroJourney, laterTramJourney))

        val earlierSummary = repository.summarizeJourneyRewards(earlierMetroJourney)

        assertEquals(earlierMetroJourney.id, earlierSummary.journeyId)
        assertTrue(earlierSummary.repeatVisitLocations.isEmpty())
        assertTrue(earlierSummary.newlyDiscoveredLocations.any { it.id == rautatientoriStation().id })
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
