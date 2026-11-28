package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.data.catalog.DefaultModeCatalogRepository
import com.proj.hslnav.core.data.catalog.InMemoryModeCatalogLocalDataSource
import com.proj.hslnav.core.data.catalog.OfflineModeCatalogLoader
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.territory.BundledTerritoryRepository
import com.proj.hslnav.core.database.DatabaseJourney
import com.proj.hslnav.core.database.JourneyLocalDataSource
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.ModeCatalogDataSource
import com.proj.hslnav.core.network.NetworkCatalogMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkModeCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultJourneyAndProgressionRepositoryTest {
    @Test
    fun acceptJourneyPersistsUpdatesProgressionAndGlobalResetClearsEverything() = runTest {
        val journeyLocal = InMemoryJourneyLocalDataSource()
        val catalogLocal = InMemoryModeCatalogLocalDataSource()
        val territoryRepository = BundledTerritoryRepository()
        val modeCatalogRepository = DefaultModeCatalogRepository(
            remoteDataSource = object : ModeCatalogDataSource {
                override suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog =
                    throw NetworkFailure.Configuration()
            },
            localDataSource = catalogLocal,
            offlineLoader = OfflineModeCatalogLoader(),
        )
        val journeyRepository = DefaultJourneyRepository(
            localDataSource = journeyLocal,
            territoryRepository = territoryRepository,
            modeCatalogRepository = modeCatalogRepository,
        )
        val progressionRepository = DefaultProgressionRepository(
            journeyRepository = journeyRepository,
            territoryRepository = territoryRepository,
            modeCatalogRepository = modeCatalogRepository,
        )

        val acceptedJourney = Journey(
            id = "sim-metro-1",
            title = "Metro East to West",
            source = JourneySource.SIMULATED,
            startedAtEpochMillis = 10_000L,
            finishedAtEpochMillis = 20_000L,
            visitedStops = listOf(
                JourneyVisitedStop(
                    stopId = "HSL:1020601",
                    stopName = "Kamppi platform 1",
                    stopPosition = GeoPoint(60.1689, 24.9317),
                    stopKind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.METRO),
                    visitedAtEpochMillis = 12_000L,
                    parentStationId = "HSL:1000002",
                    parentStationName = "Kamppi",
                    parentStationPosition = GeoPoint(60.1689, 24.9317),
                ),
            ),
            path = listOf(
                JourneyPathPoint(GeoPoint(60.1689, 24.9317), 10_000L),
                JourneyPathPoint(GeoPoint(60.1712, 24.9414), 20_000L),
            ),
        )

        val rewardSummary = journeyRepository.acceptJourney(acceptedJourney).getOrThrow()
        assertEquals(listOf("HSL:1000002"), rewardSummary.newlyDiscoveredLocations.map { it.id })
        assertEquals(55, rewardSummary.totalXpEarned)
        assertTrue(rewardSummary.leveledUp)

        val savedJourney = journeyRepository.getJourneyById("sim-metro-1")
        assertEquals("HSL:1020601", savedJourney?.visitedStops?.single()?.stopId)
        assertEquals("HSL:1000002", savedJourney?.visitedStops?.single()?.parentStationId)

        val populatedProgression = progressionRepository.getCurrentProgression()
        assertEquals(1, populatedProgression.journeysCount)
        assertEquals(1, populatedProgression.discoveredLocationCount)
        assertEquals(55, populatedProgression.totalXp)
        assertEquals(2, populatedProgression.level.level)

        // Global reset clears all accepted journeys and derived progress cleanly
        journeyRepository.resetAllProgress().getOrThrow()

        assertTrue(journeyRepository.getJourneys().isEmpty())
        val resetProgression = progressionRepository.getCurrentProgression()
        assertEquals(0, resetProgression.journeysCount)
        assertEquals(0, resetProgression.discoveredLocationCount)
        assertEquals(0, resetProgression.totalXp)
        assertEquals(1, resetProgression.level.level)
        assertEquals(0, resetProgression.unlockedAchievementsCount)
        assertEquals(ProgressionEngine.CHALLENGE_FIRST_JOURNEY, resetProgression.activeSuggestedChallenge?.id)
    }
}

private class InMemoryJourneyLocalDataSource : JourneyLocalDataSource {
    private val journeys = MutableStateFlow<List<DatabaseJourney>>(emptyList())

    override fun observeJourneys(): Flow<List<DatabaseJourney>> = journeys

    override suspend fun getJourneys(): List<DatabaseJourney> = journeys.value

    override suspend fun getJourneyById(id: String): DatabaseJourney? =
        journeys.value.firstOrNull { it.id == id }

    override suspend fun saveAcceptedJourney(journey: DatabaseJourney) {
        check(journeys.value.none { it.id == journey.id }) { "Duplicate journey ID ${journey.id}" }
        journeys.value = journeys.value + journey
    }

    override suspend fun resetAllJourneys() {
        journeys.value = emptyList()
    }
}
