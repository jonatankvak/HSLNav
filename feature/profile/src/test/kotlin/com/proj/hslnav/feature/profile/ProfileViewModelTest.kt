package com.proj.hslnav.feature.profile

import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeModeStopCatalogRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val journeyRepository = FakeJourneyRepository()

    private lateinit var viewModel: ProfileViewModel

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // Loading runs on a background thread and must be done before the main dispatcher is reset.
        runBlocking { viewModel.viewModelScope.coroutineContext.job.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    @Test
    fun followsAcceptedJourneysAndReset() = runTest {
        viewModel = ProfileViewModel(
            DefaultProgressionRepository(journeyRepository, FakeTerritoryRepository(), FakeModeStopCatalogRepository()),
            journeyRepository,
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
        viewModel = ProfileViewModel(FakeProgressionRepository(), journeyRepository)

        journeyRepository.resetFailure = IllegalStateException("database unavailable")
        viewModel.onResetProgress()
        assertTrue(viewModel.resetFailed.value)

        journeyRepository.resetFailure = null
        viewModel.onResetProgress()
        assertFalse(viewModel.resetFailed.value)
    }

    @Test
    fun showsAnErrorWhenNothingCouldBeLoaded() = runTest {
        viewModel = createViewModel(flow { error("database unavailable") })

        assertEquals(ProfileUiState.Error, viewModel.uiState.first { it != ProfileUiState.Loading })
    }

    @Test
    fun returningToTheTab_showsTheLastProgressWhileLoadingAgain() = runTest {
        val progression = samplePopulatedPlayerProgression()
        var subscriptions = 0
        viewModel = createViewModel(
            flow {
                if (subscriptions++ == 0) emit(progression)
                awaitCancellation()
            },
        )
        viewModel.awaitProgression { true }

        assertEquals(ProfileUiState.Content(progression), viewModel.uiState.first())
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
    )
}
