package com.proj.hslnav.feature.profile

import com.proj.hslnav.core.data.attribution.DataAttributionRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitDataFreshness
import com.proj.hslnav.core.testing.fakes.FakeDataAttributionRepository
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.samplePlayerProgression
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val journeyRepository = FakeJourneyRepository()
    private val dataAttributionRepository = FakeDataAttributionRepository()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun followsAcceptedJourneysAndReset() = runTest {
        val viewModel = ProfileViewModel(
            DefaultProgressionRepository(
                journeyRepository,
                FakeTerritoryRepository(),
                FakeModeStopCatalogRepository(),
                dispatcher,
            ),
            journeyRepository,
            dataAttributionRepository,
            NoOpFieldRecorder,
        )
        assertEquals(0, viewModel.awaitProgression { it.journeysCount == 0 }.totalXp)

        journeyRepository.saveAcceptedJourney(sampleSimulatedMetroJourney()).getOrThrow()
        assertEquals(2, viewModel.awaitProgression { it.journeysCount == 1 }.discoveredLocationCount)

        viewModel.onResetProgress()
        assertEquals(0, viewModel.awaitProgression { it.journeysCount == 0 }.totalXp)
        assertFalse(viewModel.resetFailed.value)
    }

    @Test
    fun failedReset_isReportedUntilAResetSucceeds() = runTest {
        val viewModel = ProfileViewModel(
            FakeProgressionRepository(),
            journeyRepository,
            dataAttributionRepository,
            NoOpFieldRecorder,
        )

        journeyRepository.resetFailure = IllegalStateException("database unavailable")
        viewModel.onResetProgress()
        assertTrue(viewModel.resetFailed.value)

        journeyRepository.resetFailure = null
        viewModel.onResetProgress()
        assertFalse(viewModel.resetFailed.value)
    }

    @Test
    fun showsAnErrorWhenNothingCouldBeLoaded() = runTest {
        val viewModel = createViewModel(flow { error("database unavailable") })

        assertEquals(ProfileUiState.Error, viewModel.uiState.first { it != ProfileUiState.Loading })
    }

    @Test
    fun failureAfterLoading_keepsTheLastProgress() = runTest {
        val progression = samplePopulatedPlayerProgression()
        val failure = CompletableDeferred<Nothing>()
        val viewModel = createViewModel(
            flow {
                emit(progression)
                failure.await()
            },
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)

        failure.completeExceptionally(IllegalStateException("database unavailable"))
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)
    }

    @Test
    fun concurrentReset_ignoresSecondCallWhileResetIsInProgress() = runTest {
        val gate = CompletableDeferred<Unit>()
        var resetCalls = 0
        val slowJourneyRepository = object : JourneyRepository by FakeJourneyRepository() {
            override suspend fun resetAllJourneys(): Result<Unit> {
                resetCalls++
                gate.await()
                return Result.success(Unit)
            }
        }
        val viewModel = ProfileViewModel(
            FakeProgressionRepository(),
            slowJourneyRepository,
            dataAttributionRepository,
            NoOpFieldRecorder,
        )

        viewModel.onResetProgress()
        assertTrue(viewModel.isResetting.value)
        viewModel.onResetProgress()
        assertEquals(1, resetCalls)

        gate.complete(Unit)
        assertFalse(viewModel.isResetting.value)
        assertFalse(viewModel.resetFailed.value)
    }

    @Test
    fun reset_reloadsProgressWhenTheStreamHadStopped() = runTest {
        val populated = samplePopulatedPlayerProgression()
        val empty = samplePlayerProgression()
        val failure = CompletableDeferred<Unit>()
        var attempts = 0
        val viewModel = createViewModel(
            flow {
                if (attempts++ == 0) {
                    emit(populated)
                    failure.await()
                    error("database unavailable")
                }
                emit(empty)
            },
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        failure.complete(Unit)
        assertEquals(ProfileUiState.Content(populated), viewModel.uiState.value)

        viewModel.onResetProgress()
        assertEquals(ProfileUiState.Content(empty), viewModel.uiState.value)
    }

    @Test
    fun retry_recoversFromStreamError() = runTest {
        val progression = samplePopulatedPlayerProgression()
        var attempts = 0
        val viewModel = createViewModel(
            flow {
                if (attempts++ == 0) error("database unavailable")
                emit(progression)
            },
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(ProfileUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)
    }

    @Test
    fun error_leavingAndReturningWithinFiveSeconds_keepsErrorUntilExplicitRetry() = runTest(dispatcher) {
        val progression = samplePopulatedPlayerProgression()
        var attempts = 0
        val viewModel = createViewModel(
            flow {
                if (attempts++ == 0) error("database unavailable")
                emit(progression)
            },
        )
        val firstCollector = launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(ProfileUiState.Error, viewModel.uiState.value)
        firstCollector.cancel()

        advanceTimeBy(2_000)
        runCurrent()
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(1, attempts)
        assertEquals(ProfileUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()
        assertEquals(2, attempts)
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)
    }

    @Test
    fun returningToTheTab_showsTheLastProgressWhileLoadingAgain() = runTest(dispatcher) {
        val progression = samplePopulatedPlayerProgression()
        var subscriptions = 0
        val viewModel = createViewModel(
            flow {
                if (subscriptions++ == 0) emit(progression)
                awaitCancellation()
            },
        )
        val firstCollector = launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)
        firstCollector.cancel()

        advanceTimeBy(6_000)
        runCurrent()
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }

        assertEquals(2, subscriptions)
        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.value)
    }

    @Test
    fun observesTransitDataFreshnessAndKeepsNullWhileLoadingOrOnError() = runTest {
        val viewModel = ProfileViewModel(
            FakeProgressionRepository(),
            journeyRepository,
            dataAttributionRepository,
            NoOpFieldRecorder,
        )
        assertNull(viewModel.dataFreshness.value)

        backgroundScope.launch(dispatcher) { viewModel.dataFreshness.collect {} }
        assertEquals(TransitDataFreshness(), viewModel.dataFreshness.value)

        val updated = TransitDataFreshness(
            latestTransitDataReceivedAtEpochMillis = 1_798_320_000_000L,
            nearbyTransitReceivedAtEpochMillis = 1_798_320_000_000L,
        )
        dataAttributionRepository.setFreshness(updated)
        assertEquals(updated, viewModel.dataFreshness.value)

        val failingViewModel = ProfileViewModel(
            FakeProgressionRepository(),
            journeyRepository,
            object : DataAttributionRepository {
                override fun observeTransitDataFreshness(): Flow<TransitDataFreshness> =
                    flow { error("cache metadata unavailable") }
            },
            NoOpFieldRecorder,
        )
        backgroundScope.launch(dispatcher) { failingViewModel.dataFreshness.collect {} }
        assertNull(failingViewModel.dataFreshness.value)
    }

    @Test
    fun retry_reloadsTransitDataFreshness() = runTest {
        val freshness = TransitDataFreshness(latestTransitDataReceivedAtEpochMillis = 1_798_320_000_000L)
        var attempts = 0
        val viewModel = ProfileViewModel(
            FakeProgressionRepository(),
            journeyRepository,
            object : DataAttributionRepository {
                override fun observeTransitDataFreshness(): Flow<TransitDataFreshness> = flow {
                    if (attempts++ == 0) error("cache metadata unavailable")
                    emit(freshness)
                }
            },
            NoOpFieldRecorder,
        )
        backgroundScope.launch(dispatcher) { viewModel.dataFreshness.collect {} }
        assertNull(viewModel.dataFreshness.value)

        viewModel.onRetry()
        assertEquals(freshness, viewModel.dataFreshness.value)
    }

    private suspend fun ProfileViewModel.awaitProgression(
        predicate: (PlayerProgression) -> Boolean,
    ): PlayerProgression {
        val state = uiState.first { it is ProfileUiState.Content && predicate(it.progression) }
        return (state as ProfileUiState.Content).progression
    }

    private fun createViewModel(progression: Flow<PlayerProgression>) = ProfileViewModel(
        object : ProgressionRepository by FakeProgressionRepository() {
            override fun observeProgression() = progression
        },
        journeyRepository,
        dataAttributionRepository,
        NoOpFieldRecorder,
    )
}
