package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.data.catalog.BundledModeStopCatalogAssetSource
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.territory.BundledTerritoryAssetSource
import com.proj.hslnav.core.data.territory.DefaultTerritoryRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fixtures.sampleMetroJourney
import kotlin.coroutines.ContinuationInterceptor
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultProgressionRepositoryTest {
    private val territoryRepository = DefaultTerritoryRepository(BundledTerritoryAssetSource(Dispatchers.Unconfined))
    private val bundledCatalogAssetSource = BundledModeStopCatalogAssetSource(Dispatchers.Unconfined)
    private val catalogs = TrackedMode.entries.map { mode ->
        ModeStopCatalog(
            mode = mode,
            locations = runBlocking { bundledCatalogAssetSource.getCatalogLocations(mode) },
            updatedAtEpochMillis = 0L,
            source = ModeStopCatalogSource.OFFLINE_FALLBACK,
        )
    }

    @Test
    fun summarizeJourneyRewardsExcludesLaterJourneysInRepository() = runTest {
        val kamppiStop = JourneyVisitedStop(
            stopId = "HSL:1040601",
            stopName = "Kamppi platform 1",
            stopPosition = GeoPoint(60.1689, 24.9317),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.METRO),
            visitedAtEpochMillis = 1_500L,
            parentStationId = "HSL:1000102",
            parentStationName = "Kamppi",
            parentStationPosition = GeoPoint(60.1689, 24.9317),
        )
        val earlierJourney = Journey(
            id = "j-1",
            title = "Earlier journey",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(kamppiStop),
            path = listOf(JourneyPathPoint(GeoPoint(60.1689, 24.9317), 1_000L)),
        )
        val laterJourney = Journey(
            id = "j-2",
            title = "Later repeat journey",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 5_000L,
            finishedAtEpochMillis = 6_000L,
            visitedStops = listOf(kamppiStop.copy(visitedAtEpochMillis = 5_500L)),
            path = listOf(JourneyPathPoint(GeoPoint(60.1689, 24.9317), 5_000L)),
        )

        val journeyRepository = FakeJourneyRepository(listOf(earlierJourney, laterJourney))
        val progressionRepository = DefaultProgressionRepository(
            journeyRepository = journeyRepository,
            territoryRepository = territoryRepository,
            modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sharingScope = backgroundScope,
        )

        // Summarizing earlierJourney while laterJourney is already persisted must NOT treat laterJourney as prior.
        val earlierSummary = progressionRepository.summarizeJourneyRewards(earlierJourney)
        assertEquals(listOf("HSL:1000102"), earlierSummary.newlyDiscoveredLocations.map { it.id })
        assertTrue(earlierSummary.repeatVisitLocations.isEmpty())
        assertEquals(10, earlierSummary.discoveryXp)
        assertEquals(0, earlierSummary.repeatJourneyXp)
        assertEquals(55, earlierSummary.totalXpEarned)
        assertTrue(earlierSummary.newlyUnlockedAchievements.any { it.id == ProgressionEngine.ACHIEVEMENT_FIRST_RIDE })

        // Summarizing laterJourney properly treats earlierJourney as prior.
        val laterSummary = progressionRepository.summarizeJourneyRewards(laterJourney)
        assertTrue(laterSummary.newlyDiscoveredLocations.isEmpty())
        assertEquals(listOf("HSL:1000102"), laterSummary.repeatVisitLocations.map { it.id })
        assertEquals(5, laterSummary.totalXpEarned)
    }

    @Test
    fun summarizeJourneyRewardsOrdersTiesUsingFinishedAtAndId() = runTest {
        val stop = JourneyVisitedStop(
            stopId = "HSL:1040601",
            stopName = "Kamppi",
            stopPosition = GeoPoint(60.1689, 24.9317),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.METRO),
            visitedAtEpochMillis = 1_000L,
        )
        val firstById = Journey(
            id = "a-first",
            title = "First",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(stop),
            path = emptyList(),
        )
        val secondById = Journey(
            id = "b-second",
            title = "Second",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = 2_000L,
            visitedStops = listOf(stop),
            path = emptyList(),
        )

        val progressionRepository = DefaultProgressionRepository(
            journeyRepository = FakeJourneyRepository(listOf(secondById, firstById)),
            territoryRepository = territoryRepository,
            modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sharingScope = backgroundScope,
        )

        assertEquals(55, progressionRepository.summarizeJourneyRewards(firstById).totalXpEarned)
        assertEquals(5, progressionRepository.summarizeJourneyRewards(secondById).totalXpEarned)
    }

    @Test
    fun derivesOnTheGivenDispatcher() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        val usedDispatchers = mutableListOf<ContinuationInterceptor?>()
        val repository = DefaultProgressionRepository(
            journeyRepository = FakeJourneyRepository(emptyList()),
            territoryRepository = object : TerritoryRepository by territoryRepository {
                override suspend fun getTerritories(): List<Territory> {
                    usedDispatchers += currentCoroutineContext()[ContinuationInterceptor]
                    return territoryRepository.getTerritories()
                }
            },
            modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
            dispatcher = background,
            sharingScope = backgroundScope,
        )

        repository.observeProgression().first()
        repository.observeJourneyHistory().first()

        assertEquals(listOf<ContinuationInterceptor?>(background, background), usedDispatchers)
    }

    @Test
    fun switchingTabsReadsJourneysOnceAndStaysUpToDate() = runTest {
        val journeyRepository = ObservedJourneyRepository()
        val repository = createRepository(journeyRepository)

        // Explore and Profile both show progression.
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(1, journeyRepository.observers)

        advanceTimeBy(1.hours)
        journeyRepository.saveAcceptedJourney(sampleMetroJourney()).getOrThrow()
        runCurrent()

        assertEquals(1, repository.observeProgression().first().journeysCount)
        assertEquals(1, journeyRepository.observers)

        assertEquals(1, repository.observeJourneyHistory().first().size)
        assertEquals(1, repository.observeJourneyHistory().first().size)
        assertEquals(2, journeyRepository.observers)
    }

    @Test
    fun failureReachesEveryCollectorAndTheNextOneStartsOver() = runTest {
        val databaseError = IllegalStateException("database unavailable")
        val failure = CompletableDeferred<Nothing>()
        val journeyRepository = ObservedJourneyRepository { if (it == 1) failure.await() }
        val repository = createRepository(journeyRepository)
        val collectors = List(2) {
            async { runCatching { repository.observeProgression().collect {} }.exceptionOrNull()?.message }
        }
        runCurrent()

        failure.completeExceptionally(databaseError)
        assertEquals(List(2) { databaseError.message }, collectors.awaitAll())

        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(2, journeyRepository.observers)
    }

    @Test
    fun repeatedFailuresCanBeRetriedUntilLoadingWorks() = runTest {
        val journeyRepository = ObservedJourneyRepository { if (it <= 2) error("database unavailable") }
        val repository = createRepository(journeyRepository)

        repeat(2) {
            assertTrue(runCatching { repository.observeJourneyHistory().first() }.isFailure)
        }

        assertTrue(repository.observeJourneyHistory().first().isEmpty())
        assertEquals(3, journeyRepository.observers)
    }

    @Test
    fun currentProgressionIncludesAJourneySavedJustBefore() = runTest {
        val journeyRepository = ObservedJourneyRepository()
        val repository = createRepository(journeyRepository, StandardTestDispatcher(testScheduler))
        assertEquals(0, repository.observeProgression().first().journeysCount)

        journeyRepository.saveAcceptedJourney(sampleMetroJourney()).getOrThrow()

        assertEquals(1, repository.getCurrentProgression().journeysCount)
    }

    @Test
    fun failureWhileUnwatched_restartsFreshForTheNextCollector() = runTest {
        val failFirstStream = CompletableDeferred<Unit>()
        var attempts = 0
        val journeyRepository = object : JourneyRepository by FakeJourneyRepository(emptyList()) {
            override fun observeJourneys(): Flow<List<Journey>> = flow {
                val attempt = ++attempts
                emit(emptyList())
                if (attempt == 1) {
                    failFirstStream.await()
                    error("database unavailable")
                }
            }
        }
        val repository = createRepository(journeyRepository)
        assertEquals(0, repository.observeProgression().first().journeysCount)

        failFirstStream.complete(Unit)
        runCurrent()

        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(2, attempts)
    }

    private fun TestScope.createRepository(
        journeyRepository: JourneyRepository,
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
    ) = DefaultProgressionRepository(
        journeyRepository = journeyRepository,
        territoryRepository = territoryRepository,
        modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
        dispatcher = dispatcher,
        sharingScope = backgroundScope,
    )
}

private class FakeJourneyRepository(
    initial: List<Journey>,
) : JourneyRepository {
    private val journeys = MutableStateFlow(initial)

    override fun observeJourneys(): Flow<List<Journey>> = journeys

    override suspend fun getJourneys(): List<Journey> = journeys.value

    override suspend fun getJourneyById(id: String): Journey? = journeys.value.firstOrNull { it.id == id }

    override suspend fun saveAcceptedJourney(journey: Journey): Result<Unit> {
        journeys.value = journeys.value + journey
        return Result.success(Unit)
    }

    override suspend fun resetAllJourneys(): Result<Unit> {
        journeys.value = emptyList()
        return Result.success(Unit)
    }
}

/** Counts the queries, and runs [beforeReading] with the number of each one. */
private class ObservedJourneyRepository(
    private val journeys: JourneyRepository = FakeJourneyRepository(emptyList()),
    private val beforeReading: suspend (Int) -> Unit = {},
) : JourneyRepository by journeys {
    var observers = 0
        private set

    override fun observeJourneys(): Flow<List<Journey>> = flow {
        beforeReading(++observers)
        emitAll(journeys.observeJourneys())
    }
}

private class StaticModeStopCatalogRepository(
    private val catalogs: List<ModeStopCatalog>,
) : ModeStopCatalogRepository {
    override fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>> = flowOf(catalogs)

    override suspend fun getModeStopCatalog(mode: TrackedMode, forceRefresh: Boolean): Result<ModeStopCatalog> =
        Result.success(catalogs.first { it.mode == mode })

    override suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean): Result<List<ModeStopCatalog>> =
        Result.success(catalogs)
}
