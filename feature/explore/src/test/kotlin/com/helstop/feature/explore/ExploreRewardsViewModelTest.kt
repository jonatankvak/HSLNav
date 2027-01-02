package com.helstop.feature.explore

import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.PlayerProgression
import com.helstop.core.testing.fakes.FakeOngoingJourneyRepository
import com.helstop.core.testing.fakes.FakeProgressionRepository
import com.helstop.core.testing.fixtures.sampleLiveTramJourney
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreRewardsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val journey = sampleLiveTramJourney()
    private val acceptedOngoing = OngoingJourney(
        id = journey.id,
        startedAtEpochMillis = journey.startedAtEpochMillis,
        phase = OngoingJourneyPhase.Ended.Accepted(
            finishedAtEpochMillis = journey.finishedAtEpochMillis,
            journeyId = journey.id,
        ),
        path = listOf(
            JourneyPathPoint(GeoPoint(60.170, 24.938), 1_000L),
            JourneyPathPoint(GeoPoint(60.171, 24.941), 5_000L),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun acceptedOngoingJourney_loadsRewardsAndDoneDismissesBackToExplorePanel() = runTest(testDispatcher) {
        val progressionRepo = FakeProgressionRepository(initialJourneys = listOf(journey))
        val ongoingRepo = FakeOngoingJourneyRepository(OngoingJourneyState.Active(acceptedOngoing))
        val viewModel = createExploreViewModel(
            progressionRepository = progressionRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        val ready = viewModel.uiState.value.rewards as? ExploreRewardsUiState.Ready
        assertNotNull(ready)
        assertEquals(journey.id, checkNotNull(ready).journeyId)
        assertEquals("Level 2!", ready.title)
        assertEquals(65, ready.totalXp)
        assertEquals(ready.totalXp, ready.baseXp + ready.rows.sumOf { it.xp ?: 0 })
        assertTrue(viewModel.uiState.value.isShowingRewards)

        viewModel.onAction(ExploreEvent.DismissRewards)
        advanceUntilIdle()

        assertEquals(1, ongoingRepo.dismissCount)
        assertNull(viewModel.uiState.value.rewards)
        assertFalse(viewModel.uiState.value.isShowingRewards)
        assertFalse(viewModel.uiState.value.isOngoingJourneyActive)
    }

    @Test
    fun failedRewardLoad_showsErrorWithPathAndRecoversOnRetry() = runTest(testDispatcher) {
        val delegate = FakeProgressionRepository(initialJourneys = listOf(journey))
        var shouldFail = true
        val flakyRepo = object : ProgressionRepository by delegate {
            override suspend fun getJourneyReveal(journeyId: String): JourneyReveal? {
                if (shouldFail) error("disk unavailable")
                return delegate.getJourneyReveal(journeyId)
            }
        }
        val ongoingRepo = FakeOngoingJourneyRepository(OngoingJourneyState.Active(acceptedOngoing))
        val viewModel = createExploreViewModel(
            progressionRepository = flakyRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        val error = viewModel.uiState.value.rewards as? ExploreRewardsUiState.Error
        assertNotNull(error)
        assertNotNull(checkNotNull(error).path)

        shouldFail = false
        viewModel.onAction(ExploreEvent.RetryRewards)
        advanceUntilIdle()

        val ready = viewModel.uiState.value.rewards as? ExploreRewardsUiState.Ready
        assertNotNull(ready)
        assertEquals(65, checkNotNull(ready).totalXp)
    }

    @Test
    fun missingSavedJourney_showsErrorAndDoneStillDismisses() = runTest(testDispatcher) {
        val progressionRepo = FakeProgressionRepository(initialJourneys = emptyList())
        val ongoingRepo = FakeOngoingJourneyRepository(OngoingJourneyState.Active(acceptedOngoing))
        val viewModel = createExploreViewModel(
            progressionRepository = progressionRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.rewards is ExploreRewardsUiState.Error)

        viewModel.onAction(ExploreEvent.DismissRewards)
        advanceUntilIdle()

        assertEquals(1, ongoingRepo.dismissCount)
        assertNull(viewModel.uiState.value.rewards)
    }

    @Test
    fun repeatJourney_whenProgressionArrivesAfterRewardLoad_updatesFeaturedTerritoryAndChoreography() =
        runTest(testDispatcher) {
            val repeatJourney = journey.copy(
                id = "repeat-journey",
                startedAtEpochMillis = journey.finishedAtEpochMillis + 60_000L,
                finishedAtEpochMillis = journey.finishedAtEpochMillis + 120_000L,
            )
            val delegate = FakeProgressionRepository(initialJourneys = listOf(journey, repeatJourney))
            val progressionGate = CompletableDeferred<Unit>()
            val gatedRepo = object : ProgressionRepository by delegate {
                override fun observeProgression(): Flow<PlayerProgression> = flow {
                    progressionGate.await()
                    emitAll(delegate.observeProgression())
                }
            }
            val repeatAccepted = acceptedOngoing.copy(
                id = repeatJourney.id,
                phase = OngoingJourneyPhase.Ended.Accepted(
                    finishedAtEpochMillis = repeatJourney.finishedAtEpochMillis,
                    journeyId = repeatJourney.id,
                ),
            )
            val viewModel = createExploreViewModel(
                progressionRepository = gatedRepo,
                ongoingJourneyRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(repeatAccepted)),
            )
            collectUiStates(viewModel)
            advanceUntilIdle()

            // Rewards loaded before progression finished streaming: featured territory starts null.
            val initialReady = checkNotNull(viewModel.uiState.value.rewards as? ExploreRewardsUiState.Ready)
            assertEquals("No new stops this time", initialReady.title)
            assertNull(initialReady.featuredTerritory)

            val choreography = ExploreRewardChoreography(
                initialRewards = initialReady,
                reducedMotion = true,
                initialFinished = true,
            )
            assertNull(choreography.hudOverrides.territory)

            // Once real progression streams in, ViewModel emits updated Ready and choreography reflects it.
            progressionGate.complete(Unit)
            advanceUntilIdle()

            val updatedReady = checkNotNull(viewModel.uiState.value.rewards as? ExploreRewardsUiState.Ready)
            assertNotNull(updatedReady.featuredTerritory)
            choreography.rewards = updatedReady
            assertEquals(updatedReady.featuredTerritory?.name, choreography.hudOverrides.territory?.name)
        }
}
