package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyRevealViewModelTest {

    private val journey = sampleSimulatedMetroJourney()
    private val savedStateHandle = SavedStateHandle(mapOf("journeyId" to journey.id))

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsTheRewardsOfTheSavedJourney() = runTest {
        val progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey))
        val viewModel = JourneyRevealViewModel(
            savedStateHandle,
            FakeJourneyRepository(listOf(journey)),
            progressionRepository,
        )

        assertEquals(
            JourneyRevealUiState.Content(journey, progressionRepository.summarizeJourneyRewards(journey)),
            viewModel.loadedState(),
        )
    }

    @Test
    fun showsAnErrorWhenTheJourneyIsNotStored() = runTest {
        val viewModel = JourneyRevealViewModel(savedStateHandle, FakeJourneyRepository(), FakeProgressionRepository())

        assertEquals(JourneyRevealUiState.Error, viewModel.loadedState())
    }

    private suspend fun JourneyRevealViewModel.loadedState() = uiState.first { it != JourneyRevealUiState.Loading }
}
