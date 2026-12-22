package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeNearbyTransitRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Covers how Explore treats repository streams that restart or fail after emitting saved progress. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelStreamLifecycleTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun resubscribingAfterStopTimeout_keepsLiveProgressUntilRepositoriesEmitAgain() = runTest(testDispatcher) {
        val progressionRepository = OneShotProgressionRepository { awaitCancellation() }
        val viewModel = createViewModel(progressionRepository, OneShotJourneyRepository { awaitCancellation() })
        val firstVisit = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        val beforeLeaving = viewModel.uiState.value
        assertEquals(liveProgression.totalXp, beforeLeaving.progress.totalXp)
        assertEquals(1, beforeLeaving.journeyTrails.size)

        firstVisit.cancel()
        advanceTimeBy(6_000)
        runCurrent()
        val statesOnReturn = mutableListOf<ExploreUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect(statesOnReturn::add)
        }
        advanceUntilIdle()

        assertEquals(2, progressionRepository.subscriptions)
        assertEquals(listOf(beforeLeaving), statesOnReturn)
    }

    @Test
    fun returningAfterStopTimeout_keepsLastFixWhileLocatingAgain() = runTest(testDispatcher) {
        val locationRepository = FakeLocationRepository(
            LocationState.Fix(HelsinkiTestCoordinates.Kallio, accuracyMeters = 5f, timestampMillis = 1_000L),
        )
        val viewModel = createViewModel(
            OneShotProgressionRepository { awaitCancellation() },
            OneShotJourneyRepository { awaitCancellation() },
            locationRepository,
        )
        val firstVisit = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        firstVisit.cancel()
        advanceTimeBy(6_000)
        runCurrent()

        locationRepository.setState(LocationState.Locating)
        val statesOnReturn = mutableListOf<ExploreUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect(statesOnReturn::add)
        }
        advanceUntilIdle()

        assertTrue(statesOnReturn.all { it.userPosition == HelsinkiTestCoordinates.Kallio })
    }

    @Test
    fun repositoryStreamFailure_keepsLastProgressAndNearbyStops() = runTest(testDispatcher) {
        val viewModel = createViewModel(
            OneShotProgressionRepository { error("database unavailable") },
            OneShotJourneyRepository { error("database unavailable") },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(NearbyTransitUiState.Empty, state.nearbyTransitState)
        assertEquals(liveProgression.totalXp, state.progress.totalXp)
        assertEquals(1, state.journeyTrails.size)
    }

    private fun createViewModel(
        progressionRepository: ProgressionRepository,
        journeyRepository: JourneyRepository,
        locationRepository: LocationRepository = FakeLocationRepository(),
    ) = ExploreViewModel(
        nearbyTransitRepository = FakeNearbyTransitRepository(),
        territoryRepository = FakeTerritoryRepository(),
        progressionRepository = progressionRepository,
        journeyRepository = journeyRepository,
        modeStopCatalogRepository = FakeModeStopCatalogRepository(),
        locationRepository = locationRepository,
        locationResolver = ExploreLocationResolver(FakeTerritoryRepository()),
        dispatchers = ExploreDispatchers(computation = testDispatcher, io = testDispatcher),
    )
}

private val savedJourney = Journey(
    id = "journey-trail",
    title = "City centre",
    source = JourneySource.SIMULATED,
    startedAtEpochMillis = 1_000L,
    finishedAtEpochMillis = 2_000L,
    visitedStops = listOf(
        JourneyVisitedStop(
            stopId = "HSL:1020601",
            stopName = "Rautatientori",
            stopPosition = GeoPoint(60.1712, 24.9414),
            stopKind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
            visitedAtEpochMillis = 1_500L,
        ),
    ),
    path = listOf(
        JourneyPathPoint(GeoPoint(60.170, 24.940), 1_000L),
        JourneyPathPoint(GeoPoint(60.171, 24.941), 2_000L),
    ),
)

private val liveProgression = ProgressionEngine.derive(
    journeys = listOf(savedJourney),
    territories = emptyList(),
    modeStopCatalogs = emptyList(),
).also { assertTrue(it.totalXp > 0) }

/** Emits on the first subscription only, then runs [afterwards], like a slow or failing Room query. */
private class OneShotProgressionRepository(
    private val afterwards: suspend () -> Unit,
) : ProgressionRepository {
    var subscriptions = 0
        private set

    override fun observeProgression(): Flow<PlayerProgression> = flow {
        if (subscriptions++ == 0) emit(liveProgression)
        afterwards()
    }

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> =
        error("Not used by ExploreViewModel")

    override suspend fun getCurrentProgression(): PlayerProgression = liveProgression

    override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary =
        error("Not used by ExploreViewModel")
}

private class OneShotJourneyRepository(
    private val afterwards: suspend () -> Unit,
) : JourneyRepository by FakeJourneyRepository() {
    private var subscriptions = 0

    override fun observeJourneys(): Flow<List<Journey>> = flow {
        if (subscriptions++ == 0) emit(listOf(savedJourney))
        afterwards()
    }
}
