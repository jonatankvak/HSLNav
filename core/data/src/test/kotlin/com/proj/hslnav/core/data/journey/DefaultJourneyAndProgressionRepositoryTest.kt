package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.catalog.BundledModeStopCatalogAssetSource
import com.proj.hslnav.core.data.catalog.DefaultModeStopCatalogRepository
import com.proj.hslnav.core.data.catalog.InMemoryModeStopCatalogApiCache
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.territory.BundledTerritoryAssetSource
import com.proj.hslnav.core.data.territory.DefaultTerritoryRepository
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.journey.StoredJourney
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.NetworkModeStopCatalog
import com.proj.hslnav.core.network.catalog.NetworkTrackedMode
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultJourneyAndProgressionRepositoryTest {
    @Test
    fun saveAcceptedJourneyUpdatesProgressionAndRewardSummaryIsIdempotentPreAndPostSave() = runTest {
        val journeyStore = InMemoryJourneyDurableStore()
        val catalogCache = InMemoryModeStopCatalogApiCache()
        val territoryRepository = DefaultTerritoryRepository(BundledTerritoryAssetSource(Dispatchers.Unconfined))
        val modeStopCatalogRepository = DefaultModeStopCatalogRepository(
            remoteSource = object : ModeStopCatalogRemoteSource {
                override suspend fun getModeStopCatalog(mode: NetworkTrackedMode): NetworkModeStopCatalog =
                    throw NetworkFailure.Configuration()
            },
            apiCache = catalogCache,
            bundledAssetSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined),
            clock = DeviceClock(),
            diagnostics = FakeDiagnostics(),
        )
        val journeyRepository = DefaultJourneyRepository(durableStore = journeyStore)
        val progressionRepository = DefaultProgressionRepository(
            journeyRepository = journeyRepository,
            territoryRepository = territoryRepository,
            modeStopCatalogRepository = modeStopCatalogRepository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )

        val acceptedJourney = Journey(
            id = "metro-1",
            title = "Metro East to West",
            // Older versions saved these, and they must stay what they are.
            source = JourneySource.SIMULATED,
            startedAtEpochMillis = 10_000L,
            finishedAtEpochMillis = 20_000L,
            visitedStops = listOf(
                JourneyVisitedStop(
                    stopId = "HSL:1040601",
                    stopName = "Kamppi platform 1",
                    stopPosition = GeoPoint(60.1689, 24.9317),
                    stopKind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.METRO),
                    visitedAtEpochMillis = 12_000L,
                    parentStationId = "HSL:1000102",
                    parentStationName = "Kamppi",
                    parentStationPosition = GeoPoint(60.1689, 24.9317),
                ),
            ),
            path = listOf(
                JourneyPathPoint(GeoPoint(60.1689, 24.9317), 10_000L),
                JourneyPathPoint(GeoPoint(60.1712, 24.9414), 20_000L),
            ),
        )

        val previewRewards = progressionRepository.summarizeJourneyRewards(acceptedJourney)
        assertEquals(listOf("HSL:1000102"), previewRewards.newlyDiscoveredLocations.map { it.id })
        assertEquals(55, previewRewards.totalXpEarned)
        assertTrue(previewRewards.leveledUp)

        journeyRepository.saveAcceptedJourney(acceptedJourney).getOrThrow()

        val revealRewards = progressionRepository.summarizeJourneyRewards(acceptedJourney)
        assertEquals(previewRewards, revealRewards)

        val savedJourney = journeyRepository.getJourneyById("metro-1")
        assertEquals(JourneySource.SIMULATED, savedJourney?.source)
        assertEquals("HSL:1040601", savedJourney?.visitedStops?.single()?.stopId)
        assertEquals("HSL:1000102", savedJourney?.visitedStops?.single()?.parentStationId)

        val populatedProgression = progressionRepository.getCurrentProgression()
        assertEquals(1, populatedProgression.journeysCount)
        assertEquals(1, populatedProgression.discoveredLocationCount)
        assertEquals(55, populatedProgression.totalXp)
        assertEquals(2, populatedProgression.level.level)

        // Global reset clears all accepted journeys and derived progress cleanly
        journeyRepository.resetAllJourneys().getOrThrow()

        assertTrue(journeyRepository.getJourneys().isEmpty())
        val resetProgression = progressionRepository.getCurrentProgression()
        assertEquals(0, resetProgression.journeysCount)
        assertEquals(0, resetProgression.discoveredLocationCount)
        assertEquals(0, resetProgression.totalXp)
        assertEquals(1, resetProgression.level.level)
        assertEquals(0, resetProgression.unlockedAchievementsCount)
        assertEquals(ProgressionEngine.CHALLENGE_FIRST_JOURNEY, resetProgression.activeSuggestedChallenge?.id)
    }

    @Test
    fun aRideKeepsItsModeWhenTheVehicleIsNotKnown() = runTest {
        val repository = DefaultJourneyRepository(durableStore = InMemoryJourneyDurableStore())
        val onTram = JourneyRide(
            vehicle = JourneyRideVehicle(TransitMode.TRAM, "HSL:1004", "4", directionId = 0, null, null),
            boardingStopId = "HSL:1",
            boardedAtEpochMillis = 1_000L,
            exitStopId = "HSL:2",
            exitedAtEpochMillis = 2_000L,
        )
        val rides = listOf(onTram, onTram.copy(vehicle = null), onTram.copy(vehicle = null, mode = null))
        val journey = sampleLiveTramJourney().copy(rides = rides)

        repository.saveAcceptedJourney(journey).getOrThrow()

        assertEquals(rides, repository.getJourneyById(journey.id)?.rides)
    }
}

private class InMemoryJourneyDurableStore : JourneyDurableStore {
    private val journeys = MutableStateFlow<List<StoredJourney>>(emptyList())

    override fun observeJourneys(): Flow<List<StoredJourney>> = journeys

    override suspend fun getJourneys(): List<StoredJourney> = journeys.value

    override suspend fun getJourneyById(id: String): StoredJourney? =
        journeys.value.firstOrNull { it.id == id }

    override suspend fun saveAcceptedJourney(journey: StoredJourney) {
        check(journeys.value.none { it.id == journey.id }) { "Duplicate journey ID ${journey.id}" }
        journeys.value = journeys.value + journey
    }

    override suspend fun resetAllJourneys() {
        journeys.value = emptyList()
    }
}
