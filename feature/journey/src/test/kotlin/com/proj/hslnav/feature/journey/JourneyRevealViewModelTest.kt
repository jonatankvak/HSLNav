package com.proj.hslnav.feature.journey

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
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsTheRewardsOfTheSavedJourney() = runTest {
        val progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey))
        val viewModel = JourneyRevealViewModel(
            journeyIdProvider = { journey.id },
            journeyRepository = FakeJourneyRepository(listOf(journey)),
            progressionRepository = progressionRepository,
            computation = dispatcher,
        )

        assertEquals(
            JourneyRevealUiState.Content(journey, progressionRepository.summarizeJourneyRewards(journey)),
            viewModel.loadedState(),
        )
    }

    @Test
    fun surfacesDroppedRideNotesWhenProvided() = runTest {
        val progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey))
        val notes = listOf("Bus 550 · Offline stretch could not be confirmed")
        val viewModel = JourneyRevealViewModel(
            journeyIdProvider = { journey.id },
            droppedRideNotesProvider = { notes },
            journeyRepository = FakeJourneyRepository(listOf(journey)),
            progressionRepository = progressionRepository,
            computation = dispatcher,
        )

        assertEquals(
            JourneyRevealUiState.Content(
                journey = journey,
                rewards = progressionRepository.summarizeJourneyRewards(journey),
                droppedRideNotes = notes,
            ),
            viewModel.loadedState(),
        )
    }

    @Test
    fun showsAnErrorWhenTheJourneyIsNotStored() = runTest {
        val viewModel = JourneyRevealViewModel(
            journeyIdProvider = { journey.id },
            journeyRepository = FakeJourneyRepository(),
            progressionRepository = FakeProgressionRepository(),
            computation = dispatcher,
        )

        assertEquals(JourneyRevealUiState.Error, viewModel.loadedState())
    }

    @Test
    fun showsAnErrorWhenJourneyIdArgumentIsMissing() = runTest {
        val viewModel = JourneyRevealViewModel(
            journeyIdProvider = { error("Missing journeyId argument") },
            journeyRepository = FakeJourneyRepository(listOf(journey)),
            progressionRepository = FakeProgressionRepository(initialJourneys = listOf(journey)),
            computation = dispatcher,
        )

        assertEquals(JourneyRevealUiState.Error, viewModel.loadedState())
    }

    private suspend fun JourneyRevealViewModel.loadedState() = uiState.first { it != JourneyRevealUiState.Loading }
}
