package com.helstop.feature.journey

import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.JourneyRideVehicle
import com.helstop.core.model.JourneySource
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fakes.FakeProgressionRepository
import com.helstop.core.testing.fixtures.sampleLiveTramJourney
import com.helstop.core.testing.fixtures.sampleMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
class JourneyDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val tram = sampleLiveTramJourney()
    private val tramRide = JourneyRide(
        vehicle = JourneyRideVehicle(TransitMode.TRAM, "HSL:1004", "4", 0, null, null),
        boardingStopId = tram.visitedStops.first().stopId,
        boardedAtEpochMillis = tram.visitedStops.first().visitedAtEpochMillis,
        exitStopId = tram.visitedStops.last().stopId,
        exitedAtEpochMillis = tram.visitedStops.last().visitedAtEpochMillis,
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsThePathStopsRidesAndXpOfTheOpenedJourney() = runTest {
        val journey = tram.copy(rides = listOf(tramRide))
        val history = FakeProgressionRepository(initialJourneys = listOf(sampleMetroJourney(), journey))

        val state = history.open(journey.id) as JourneyDetailUiState.Content

        assertEquals(journey.title, state.title)
        assertFalse(state.isSimulated)
        assertEquals(journey.path.map { it.position }, state.map.trail.points)
        assertEquals(
            "the map marks the same stops as new as the line",
            state.sections.single().stops.map { it.name to it.isNew },
            state.map.locations.map { it.name to it.newlyDiscovered },
        )
        assertTrue(state.map.locations.any { it.newlyDiscovered })
        val section = state.sections.single()
        assertEquals(JourneyRideLabel(TransitMode.TRAM, "4"), section.ride)
        assertEquals(journey.visitedStops.map { it.toTransitLocation().name }, section.stops.map { it.name })
        assertEquals(
            history.observeJourneyHistory().first().single { it.journey.id == journey.id }.xpEarned,
            state.xpEarned,
        )
    }

    @Test
    fun aStopVisitedTwiceIsListedTwiceButDrawnOnce() = runTest {
        val first = tram.visitedStops.first()
        val again = first.copy(visitedAtEpochMillis = tram.visitedStops.last().visitedAtEpochMillis + 60_000L)
        val journey = tram.copy(
            visitedStops = tram.visitedStops + again,
            finishedAtEpochMillis = again.visitedAtEpochMillis,
        )

        val state = FakeProgressionRepository(initialJourneys = listOf(journey)).open(journey.id)

        assertEquals(3, (state as JourneyDetailUiState.Content).sections.single().stops.size)
        assertEquals(2, state.map.locations.size)
    }

    @Test
    fun aJourneyWithoutAPathStillShowsItsStops() = runTest {
        val journey = tram.copy(path = emptyList())

        val state = FakeProgressionRepository(initialJourneys = listOf(journey)).open(journey.id)

        assertTrue((state as JourneyDetailUiState.Content).map.trail.points.isEmpty())
        assertEquals(2, state.map.locations.size)
    }

    @Test
    fun aFailureToReadTheHistoryShowsAnError() = runTest {
        val broken = object : ProgressionRepository by FakeProgressionRepository() {
            override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> = flow { error("disk") }
        }

        assertEquals(JourneyDetailUiState.Error, broken.open(tram.id))
    }

    @Test
    fun retryingAfterAnErrorShowsTheJourney() = runTest {
        val saved = FakeProgressionRepository(initialJourneys = listOf(tram))
        var attempts = 0
        val flaky = object : ProgressionRepository by saved {
            override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> = flow {
                if (attempts++ == 0) error("disk")
                emitAll(saved.observeJourneyHistory())
            }
        }
        val viewModel = JourneyDetailViewModel(tram.id, flaky, dispatcher)
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(JourneyDetailUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()

        assertTrue(viewModel.uiState.value is JourneyDetailUiState.Content)
    }

    @Test
    fun anOpenedJourneyDoesNotOutliveAResetOfAllProgress() = runTest {
        val history = FakeProgressionRepository(initialJourneys = listOf(tram))
        val viewModel = JourneyDetailViewModel(tram.id, history, dispatcher)
        viewModel.uiState.first { it is JourneyDetailUiState.Content }

        history.setJourneys(emptyList())

        assertEquals(JourneyDetailUiState.Error, viewModel.uiState.value)
    }

    @Test
    fun journeysSimulatedByOlderVersionsAreStillShown() = runTest {
        val journey: Journey = sampleMetroJourney().copy(source = JourneySource.SIMULATED)

        val state = FakeProgressionRepository(initialJourneys = listOf(journey)).open(journey.id)

        assertTrue((state as JourneyDetailUiState.Content).isSimulated)
        assertNull(state.sections.single().ride)
        assertEquals(journey.visitedStops.size, state.sections.single().stops.size)
    }

    @Test
    fun aJourneyThatIsNotSavedShowsAnError() = runTest {
        assertEquals(JourneyDetailUiState.Error, FakeProgressionRepository().open("missing"))
    }

    @Test
    fun durationsUseHoursAndMinutes() {
        assertEquals("1 min", journeyDuration(20_000))
        assertEquals("29 min", journeyDuration(29 * 60_000L + 30_000))
        assertEquals("1 h 5 min", journeyDuration(65 * 60_000L))
    }

    private suspend fun ProgressionRepository.open(journeyId: String) =
        JourneyDetailViewModel(journeyId, this, dispatcher).uiState.first { it != JourneyDetailUiState.Loading }
}
