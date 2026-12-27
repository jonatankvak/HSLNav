package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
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
        val history = FakeProgressionRepository(initialJourneys = listOf(sampleSimulatedMetroJourney(), journey))

        val state = history.open(journey.id) as JourneyDetailUiState.Content

        assertEquals(journey.title, state.title)
        assertFalse(state.isSimulated)
        assertEquals(journey.path.map { it.position }, state.trail.points)
        assertEquals(journey.visitedStops.map { it.toTransitLocation().name }, state.stops.map { it.name })
        assertTrue(state.mapStops.all { it.discovered })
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
        val journey = tram.copy(rides = listOf(tramRide.copy(vehicle = null)))

        val state = FakeProgressionRepository(initialJourneys = listOf(journey)).open(journey.id)

        assertNull((state as JourneyDetailUiState.Content).rides.single().routeName)
    }

    @Test
    fun simulatedJourneysHaveStopsButNoRides() = runTest {
        val journey: Journey = sampleSimulatedMetroJourney()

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

    private suspend fun FakeProgressionRepository.open(journeyId: String) =
        JourneyDetailViewModel({ journeyId }, this, dispatcher).uiState.first { it != JourneyDetailUiState.Loading }
}
