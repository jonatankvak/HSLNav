package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleMetroJourney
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

    private val journey = sampleMetroJourney()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsTheRewardsOfTheSavedJourney() = runTest {
        val progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey))
        val reveal = checkNotNull(progressionRepository.getJourneyReveal(journey.id))
        val viewModel = JourneyRevealViewModel(
            journeyId = journey.id,
            droppedRideNotes = emptyList(),
            progressionRepository = progressionRepository,
        )

        assertEquals(
            JourneyRevealUiState.Content(journey, reveal.rewards),
            viewModel.loadedState(),
        )
    }

    @Test
    fun surfacesDroppedRideNotesWhenProvided() = runTest {
        val progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey))
        val reveal = checkNotNull(progressionRepository.getJourneyReveal(journey.id))
        val notes = listOf("Bus 550 · Offline stretch could not be confirmed")
        val viewModel = JourneyRevealViewModel(
            journeyId = journey.id,
            droppedRideNotes = notes,
            progressionRepository = progressionRepository,
        )

        assertEquals(
            JourneyRevealUiState.Content(
                journey = journey,
                rewards = reveal.rewards,
                droppedRideNotes = notes,
            ),
            viewModel.loadedState(),
        )
    }

    @Test
    fun showsAnErrorWhenTheJourneyIsNotStored() = runTest {
        val viewModel = JourneyRevealViewModel(
            journeyId = journey.id,
            droppedRideNotes = emptyList(),
            progressionRepository = FakeProgressionRepository(),
        )

        assertEquals(JourneyRevealUiState.Error, viewModel.loadedState())
    }

    private suspend fun JourneyRevealViewModel.loadedState() = uiState.first { it != JourneyRevealUiState.Loading }
}
