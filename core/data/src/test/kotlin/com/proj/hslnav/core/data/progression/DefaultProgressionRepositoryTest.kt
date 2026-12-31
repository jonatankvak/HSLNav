package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.data.catalog.BundledModeStopCatalogAssetSource
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.territory.BundledTerritoryAssetSource
import com.proj.hslnav.core.data.territory.DefaultTerritoryRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.database.journey.JourneyDurableStore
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun journeyRevealExcludesLaterJourneys() = runTest {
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

        val journeyStore = InMemoryJourneyDurableStore(listOf(earlierJourney, laterJourney))
        val progressionRepository = DefaultProgressionRepository(
            journeyStore = journeyStore,
            territoryRepository = territoryRepository,
            modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sharingScope = backgroundScope,
        )

        // Revealing earlierJourney while laterJourney is already saved must NOT treat laterJourney as prior.
        val earlierSummary = checkNotNull(progressionRepository.getJourneyReveal(earlierJourney.id)).rewards
        assertEquals(listOf("HSL:1000102"), earlierSummary.newlyDiscoveredLocations.map { it.id })
        assertTrue(earlierSummary.repeatVisitLocations.isEmpty())
        assertEquals(10, earlierSummary.discoveryXp)
        assertEquals(0, earlierSummary.repeatJourneyXp)
        assertEquals(55, earlierSummary.totalXpEarned)
        assertTrue(earlierSummary.newlyUnlockedAchievements.any { it.id == ProgressionEngine.ACHIEVEMENT_FIRST_RIDE })

        // Revealing laterJourney properly treats earlierJourney as prior.
        val laterSummary = checkNotNull(progressionRepository.getJourneyReveal(laterJourney.id)).rewards
        assertTrue(laterSummary.newlyDiscoveredLocations.isEmpty())
        assertEquals(listOf("HSL:1000102"), laterSummary.repeatVisitLocations.map { it.id })
        assertEquals(5, laterSummary.totalXpEarned)
    }

    @Test
    fun journeyRevealOrdersTiesUsingFinishedAtAndId() = runTest {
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
            journeyStore = InMemoryJourneyDurableStore(listOf(secondById, firstById)),
            territoryRepository = territoryRepository,
            modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            sharingScope = backgroundScope,
        )

        assertEquals(55, progressionRepository.getJourneyReveal(firstById.id)?.rewards?.totalXpEarned)
        assertEquals(5, progressionRepository.getJourneyReveal(secondById.id)?.rewards?.totalXpEarned)
    }

    @Test
    fun derivesOnTheGivenDispatcher() = runTest {
        val background = StandardTestDispatcher(testScheduler, name = "background")
        val usedDispatchers = mutableListOf<ContinuationInterceptor?>()
        val journey = sampleMetroJourney()
        val repository = DefaultProgressionRepository(
            journeyStore = InMemoryJourneyDurableStore(listOf(journey)),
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
        repository.getJourneyReveal(journey.id)

        assertEquals(List<ContinuationInterceptor?>(3) { background }, usedDispatchers)
    }

    @Test
    fun switchingTabsReadsJourneysOnceAndStaysUpToDate() = runTest {
        val journeyStore = ObservedJourneyStore()
        val repository = createRepository(journeyStore)

        // Explore and Profile both show progression.
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(1, journeyStore.observers)

        advanceTimeBy(1.hours)
        journeyStore.saveAcceptedJourney(sampleMetroJourney())
        runCurrent()

        assertEquals(1, repository.observeProgression().first().journeysCount)
        assertEquals(1, journeyStore.observers)

        assertEquals(1, repository.observeJourneyHistory().first().size)
        assertEquals(1, repository.observeJourneyHistory().first().size)
        assertEquals(2, journeyStore.observers)
    }

    @Test
    fun failureReachesEveryCollectorAndTheNextOneStartsOver() = runTest {
        val databaseError = IllegalStateException("database unavailable")
        val failure = CompletableDeferred<Nothing>()
        val journeyStore = ObservedJourneyStore { if (it == 1) failure.await() }
        val repository = createRepository(journeyStore)
        val collectors = List(2) {
            async { runCatching { repository.observeProgression().collect {} }.exceptionOrNull()?.message }
        }
        runCurrent()

        failure.completeExceptionally(databaseError)
        assertEquals(List(2) { databaseError.message }, collectors.awaitAll())

        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(2, journeyStore.observers)
    }

    @Test
    fun repeatedFailuresCanBeRetriedUntilLoadingWorks() = runTest {
        val journeyStore = ObservedJourneyStore { if (it <= 2) error("database unavailable") }
        val repository = createRepository(journeyStore)

        repeat(2) {
            assertTrue(runCatching { repository.observeJourneyHistory().first() }.isFailure)
        }

        assertTrue(repository.observeJourneyHistory().first().isEmpty())
        assertEquals(3, journeyStore.observers)
    }

    @Test
    fun journeyRevealReadsOnceAndIncludesAJourneySavedJustBefore() = runTest {
        val journeyStore = ObservedJourneyStore()
        val repository = createRepository(journeyStore, StandardTestDispatcher(testScheduler))
        assertEquals(0, repository.observeProgression().first().journeysCount)
        val journey = sampleMetroJourney()
        journeyStore.saveAcceptedJourney(journey)

        val reveal = checkNotNull(repository.getJourneyReveal(journey.id))

        assertEquals(1, journeyStore.reads)
        assertEquals(journey, reveal.journey)
        assertEquals(journey.id, reveal.rewards.journeyId)
        assertEquals(repository.observeJourneyHistory().first().single().xpEarned, reveal.rewards.totalXpEarned)
    }

    @Test
    fun journeyRevealIsNullWhenTheJourneyIsNotSaved() = runTest {
        val repository = createRepository(InMemoryJourneyDurableStore(listOf(sampleMetroJourney())))

        assertNull(repository.getJourneyReveal("missing"))
    }

    @Test
    fun resetReturnsAllProgressToItsStartingState() = runTest {
        val journey = sampleMetroJourney()
        val journeyStore = InMemoryJourneyDurableStore(listOf(journey))
        val repository = createRepository(journeyStore)
        assertTrue(repository.observeProgression().first().totalXp > 0)
        assertEquals(1, repository.observeJourneyHistory().first().size)

        repository.resetAllProgress().getOrThrow()
        runCurrent()

        assertTrue(journeyStore.savedJourneys.isEmpty())
        assertTrue(repository.observeJourneyHistory().first().isEmpty())
        assertNull(repository.getJourneyReveal(journey.id))
        val progression = repository.observeProgression().first()
        assertEquals(0, progression.journeysCount)
        assertEquals(0, progression.discoveredLocationCount)
        assertEquals(0, progression.totalXp)
        assertEquals(1, progression.level.level)
        assertEquals(0, progression.unlockedAchievementsCount)
        assertEquals(ProgressionEngine.CHALLENGE_FIRST_JOURNEY, progression.activeSuggestedChallenge?.id)
    }

    @Test
    fun failedResetIsReturnedAndKeepsTheJourneys() = runTest {
        val databaseError = IllegalStateException("database unavailable")
        val journeyStore = InMemoryJourneyDurableStore(listOf(sampleMetroJourney()))
        journeyStore.resetFailure = databaseError
        val repository = createRepository(journeyStore)

        assertSame(databaseError, repository.resetAllProgress().exceptionOrNull())
        assertEquals(1, repository.observeProgression().first().journeysCount)
    }

    @Test(expected = CancellationException::class)
    fun cancelledResetIsNotReportedAsAFailure() = runTest {
        val journeyStore = InMemoryJourneyDurableStore()
        journeyStore.resetFailure = CancellationException("cancelled")

        createRepository(journeyStore).resetAllProgress()
    }

    @Test
    fun failureWhileUnwatched_restartsFreshForTheNextCollector() = runTest {
        val failFirstStream = CompletableDeferred<Unit>()
        var attempts = 0
        val journeyStore = object : JourneyDurableStore by InMemoryJourneyDurableStore() {
            override fun observeJourneys(): Flow<List<Journey>> = flow {
                val attempt = ++attempts
                emit(emptyList())
                if (attempt == 1) {
                    failFirstStream.await()
                    error("database unavailable")
                }
            }
        }
        val repository = createRepository(journeyStore)
        assertEquals(0, repository.observeProgression().first().journeysCount)

        failFirstStream.complete(Unit)
        runCurrent()

        assertEquals(0, repository.observeProgression().first().journeysCount)
        assertEquals(2, attempts)
    }

    private fun TestScope.createRepository(
        journeyStore: JourneyDurableStore,
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
    ) = DefaultProgressionRepository(
        journeyStore = journeyStore,
        territoryRepository = territoryRepository,
        modeStopCatalogRepository = StaticModeStopCatalogRepository(catalogs),
        dispatcher = dispatcher,
        sharingScope = backgroundScope,
    )
}

/** Counts the queries, and runs [beforeReading] with the number of each one that is observed. */
private class ObservedJourneyStore(
    private val journeys: JourneyDurableStore = InMemoryJourneyDurableStore(),
    private val beforeReading: suspend (Int) -> Unit = {},
) : JourneyDurableStore by journeys {
    var observers = 0
        private set
    var reads = 0
        private set

    override fun observeJourneys(): Flow<List<Journey>> = flow {
        beforeReading(++observers)
        emitAll(journeys.observeJourneys())
    }

    override suspend fun getJourneys(): List<Journey> {
        reads++
        return journeys.getJourneys()
    }

    override suspend fun getJourneyById(id: String): Journey? {
        reads++
        return journeys.getJourneyById(id)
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
