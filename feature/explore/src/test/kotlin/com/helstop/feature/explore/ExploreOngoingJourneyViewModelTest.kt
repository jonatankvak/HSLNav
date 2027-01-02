package com.helstop.feature.explore

import android.database.sqlite.SQLiteFullException
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.ongoing.PhoneFullException
import com.helstop.core.location.LocationState
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideStop
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop
import com.helstop.core.testing.fakes.FakeLocationRepository
import com.helstop.core.testing.fakes.FakeOngoingJourneyRepository
import com.helstop.core.testing.fixtures.HelsinkiTestCoordinates
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class ExploreOngoingJourneyViewModelTest {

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
    fun startLiveJourney_requiresPrecisePermissionAndStartsWhenGranted() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository(
            initialState = LocationState.Fix(
                position = HelsinkiTestCoordinates.Kallio,
                accuracyMeters = 1_500f,
                timestampMillis = 1_000L,
                hasPrecisePermission = false,
            ),
        ).apply { precisePermissionGranted = false }
        val ongoingRepo = FakeOngoingJourneyRepository()
        val viewModel = createExploreViewModel(
            locationRepository = locationRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.onAction(ExploreEvent.SelectStop(viewModel.uiState.value.stops.nearby.first().item.location.id))
        viewModel.onStartJourney()
        advanceUntilIdle()
        assertEquals(0, ongoingRepo.startCount)
        assertEquals(
            "No selected stop covers the answer",
            ExploreNowRow.Notice(ExploreNotice.PRECISE_LOCATION_NEEDED),
            viewModel.uiState.value.nowRow,
        )

        locationRepo.precisePermissionGranted = true
        locationRepo.setState(
            LocationState.Fix(
                position = HelsinkiTestCoordinates.Kallio,
                accuracyMeters = 8f,
                timestampMillis = 2_000L,
                hasPrecisePermission = true,
            ),
        )
        viewModel.onStartJourney()
        advanceUntilIdle()
        assertEquals(1, ongoingRepo.startCount)
        assertNull(viewModel.uiState.value.startNotice)
        assertTrue(viewModel.uiState.value.isOngoingJourneyActive)
    }

    @Test
    fun returnFromSettings_clearsThePreciseLocationNoticeOnlyWhenAllowed() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository().apply { precisePermissionGranted = false }
        val viewModel = createExploreViewModel(locationRepository = locationRepo)
        collectUiStates(viewModel)
        viewModel.onRequirePreciseLocation()

        viewModel.onRefreshLocation()
        advanceUntilIdle()
        assertEquals(ExploreNotice.PRECISE_LOCATION_NEEDED, viewModel.uiState.value.startNotice)

        locationRepo.precisePermissionGranted = true
        viewModel.onRefreshLocation()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.startNotice)
    }

    @Test
    fun ongoingJourney_lightsUpPassedStopsAndAddsActiveTrailWithoutChangingXp() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository()
        val ongoingRepo = FakeOngoingJourneyRepository()
        val viewModel = createExploreViewModel(
            locationRepository = locationRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        val distantPassedStop = TransitLocation(
            id = "HSL:9999999",
            name = "Katajanokka",
            position = GeoPoint(60.167, 24.968),
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
        )
        val ride = Ride(
            vehicle = RideVehicle(
                id = LiveVehicleId(1, 401),
                mode = TransitMode.TRAM,
                routeId = "HSL:1004",
                routeName = "4",
                directionId = 0,
                tripId = "trip-4",
                serviceDate = LocalDate.of(2026, 12, 27),
            ),
            stops = listOf(RideStop(VehicleTripStop(distantPassedStop, parentStation = null), 5_000L)),
        )
        ongoingRepo.setState(
            OngoingJourneyState.Active(
                OngoingJourney(
                    id = "live-1",
                    startedAtEpochMillis = 1_000L,
                    phase = OngoingJourneyPhase.Tracking(),
                    path = listOf(
                        JourneyPathPoint(GeoPoint(60.170, 24.940), 1_000L),
                        JourneyPathPoint(GeoPoint(60.168, 24.960), 5_000L),
                    ),
                    rides = listOf(MatchedRide(RideStatus.ONGOING, listOf(ride))),
                ),
            ),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val litStop = state.stops.mapItems.firstOrNull { it.id == "HSL:9999999" }
        assertNotNull(litStop)
        assertTrue(checkNotNull(litStop).discovered)
        assertTrue(litStop.newlyDiscovered)
        assertEquals(
            JourneyTrail(
                id = "ongoing-live-1",
                points = listOf(GeoPoint(60.170, 24.940), GeoPoint(60.168, 24.960)),
            ),
            state.activeJourneyTrail,
        )
        // XP waits for the reveal.
        assertEquals(0, state.progression.totalXp)
    }

    @Test
    fun startFailure_saysWhyAndStopSelectionIsIgnoredWhileOngoing() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository()
        val ongoingRepo = FakeOngoingJourneyRepository().apply {
            startResult = Result.failure(IllegalStateException("not saved"))
        }
        val viewModel = createExploreViewModel(
            locationRepository = locationRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.onStartJourney()
        advanceUntilIdle()
        assertEquals(ExploreNotice.START_FAILED, viewModel.uiState.value.startNotice)

        ongoingRepo.startResult = Result.failure(PhoneFullException(SQLiteFullException()))
        viewModel.onStartJourney()
        advanceUntilIdle()
        assertEquals(ExploreNotice.PHONE_FULL, viewModel.uiState.value.startNotice)

        viewModel.onAction(ExploreEvent.DismissStartNotice)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.startNotice)

        ongoingRepo.startResult = Result.success(Unit)
        viewModel.onStartJourney()
        advanceUntilIdle()
        viewModel.onAction(ExploreEvent.SelectStop("HSL:1000103"))
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.selectedStopId)
    }

    @Test
    fun journeyThatEndsWhileExploreIsNotShown_isGoneOnReturnWithoutUsingLocation() = runTest(testDispatcher) {
        val tracking = OngoingJourney(
            id = "journey",
            startedAtEpochMillis = 1_000L,
            phase = OngoingJourneyPhase.Tracking(),
        )
        val locationRepository = FakeLocationRepository()
        val ongoingRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking))
        val viewModel = createExploreViewModel(
            locationRepository = locationRepository,
            ongoingJourneyRepository = ongoingRepository,
        )
        val firstVisit = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(tracking, viewModel.uiState.value.ongoingJourney)
        firstVisit.cancel()
        advanceUntilIdle()

        val ended = tracking.copy(
            phase = OngoingJourneyPhase.Ended.Accepted(finishedAtEpochMillis = 2_000L, journeyId = "journey"),
        )
        ongoingRepository.setState(OngoingJourneyState.Active(ended))
        advanceUntilIdle()
        assertEquals(ended, viewModel.uiState.value.ongoingJourney)
        ongoingRepository.dismiss()
        advanceUntilIdle()
        assertFalse(locationRepository.isObserved)

        val statesOnReturn = collectUiStates(viewModel)
        advanceUntilIdle()
        assertTrue(statesOnReturn.all { it.ongoingJourney == null })
        assertTrue(locationRepository.isObserved)
    }

    @Test
    fun journeyDismissedBeforeExploreIsShown_isGoneOnFirstFrameWithoutLocation() = runTest(testDispatcher) {
        val ended = OngoingJourney(
            id = "journey",
            startedAtEpochMillis = 1_000L,
            phase = OngoingJourneyPhase.Ended.Accepted(finishedAtEpochMillis = 2_000L, journeyId = "journey"),
        )
        val locationRepository = FakeLocationRepository()
        val ongoingRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val viewModel = createExploreViewModel(
            locationRepository = locationRepository,
            ongoingJourneyRepository = ongoingRepository,
        )
        advanceUntilIdle()

        ongoingRepository.dismiss()
        advanceUntilIdle()
        assertFalse(locationRepository.isObserved)
        assertNull(viewModel.uiState.value.ongoingJourney)

        val shownStates = collectUiStates(viewModel)
        advanceUntilIdle()
        assertTrue(shownStates.all { it.ongoingJourney == null })
        assertTrue(locationRepository.isObserved)
    }

    @Test
    fun dismissingAnEndedJourneyWithoutVerifiedRides_showsTheMapAgain() = runTest(testDispatcher) {
        val ended = OngoingJourney(
            id = "ended",
            startedAtEpochMillis = 1_000L,
            phase = OngoingJourneyPhase.Ended.NothingVerified(finishedAtEpochMillis = 2_000L),
        )
        val ongoingRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val viewModel = createExploreViewModel(ongoingJourneyRepository = ongoingRepository)
        val states = collectUiStates(viewModel)
        advanceUntilIdle()

        ongoingRepository.dismiss()
        advanceUntilIdle()

        val journeys = states.map { it.ongoingJourney }
        assertEquals(listOf(ended, null), journeys.distinct())
        assertNull(journeys.last())
    }

    @Test
    fun dismissingTwice_doesNotKeepLocationUpdatesRunning() = runTest(testDispatcher) {
        val ended = OngoingJourney(
            id = "ended",
            startedAtEpochMillis = 1_000L,
            phase = OngoingJourneyPhase.Ended.NothingVerified(finishedAtEpochMillis = 2_000L),
        )
        val locationRepository = FakeLocationRepository()
        val ongoingRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val viewModel = createExploreViewModel(
            locationRepository = locationRepository,
            ongoingJourneyRepository = ongoingRepository,
        )
        val explore = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(locationRepository.isObserved)

        repeat(2) {
            ongoingRepository.dismiss()
            advanceUntilIdle()
        }
        explore.cancel()
        advanceUntilIdle()

        assertFalse(locationRepository.isObserved)
    }
}
