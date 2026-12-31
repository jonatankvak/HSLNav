package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import com.proj.hslnav.core.testing.fixtures.sampleMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
        assertEquals(journey.visitedStops.map { it.toTransitLocation().name }, state.stops.map { it.name })
        assertTrue(state.map.locations.all { it.discovered })
        val ride = state.rides.single()
        assertEquals(TransitMode.TRAM to "4", ride.mode to ride.routeName)
        assertEquals(state.stops.first().name to state.stops.last().name, ride.fromName to ride.toName)
        assertEquals(
            history.observeJourneyHistory().first().single { it.journey.id == journey.id }.xpEarned,
            state.xpEarned,
        )
    }

    @Test
    fun aRideOnAnUnknownVehicleIsShownWithoutARoute() = runTest {
        val rides = listOf(TransitMode.TRAM, null).map { mode -> tramRide.copy(vehicle = null, mode = mode) }
        val journey = tram.copy(rides = rides)

        val state = FakeProgressionRepository(initialJourneys = listOf(journey)).open(journey.id)

        val shown = (state as JourneyDetailUiState.Content).rides
        assertEquals(listOf(null, null), shown.map { it.routeName })
        assertEquals("null when the mode would be a guess", listOf(TransitMode.TRAM, null), shown.map { it.mode })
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

        assertEquals(3, (state as JourneyDetailUiState.Content).stops.size)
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
        assertTrue(state.rides.isEmpty())
        assertEquals(journey.visitedStops.size, state.stops.size)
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
