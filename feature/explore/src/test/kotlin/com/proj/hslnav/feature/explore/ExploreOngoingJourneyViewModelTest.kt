package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import com.proj.hslnav.core.testing.fakes.FakeDiagnosticsConsentRepository
import com.proj.hslnav.core.testing.fakes.FakeLocationRepository
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fixtures.HelsinkiTestCoordinates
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

        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start)
        advanceUntilIdle()
        assertEquals(0, ongoingRepo.startCount)
        assertTrue(viewModel.uiState.value.preciseLocationNeededForStart)

        locationRepo.precisePermissionGranted = true
        locationRepo.setState(
            LocationState.Fix(
                position = HelsinkiTestCoordinates.Kallio,
                accuracyMeters = 8f,
                timestampMillis = 2_000L,
                hasPrecisePermission = true,
            ),
        )
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start)
        advanceUntilIdle()
        assertEquals(1, ongoingRepo.startCount)
        assertFalse(viewModel.uiState.value.preciseLocationNeededForStart)
        assertTrue(viewModel.uiState.value.isOngoingJourneyActive)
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
                    finishedAtEpochMillis = null,
                    phase = OngoingJourneyPhase.TRACKING,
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
        assertNotNull(state.activeJourneyTrail)
        // XP waits for the reveal.
        assertEquals(0, state.progression.totalXp)
    }

    @Test
    fun startFailure_setsErrorBannerAndStopSelectionIsIgnoredWhileOngoing() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository()
        val ongoingRepo = FakeOngoingJourneyRepository().apply {
            startResult = Result.failure(IllegalStateException("disk full"))
        }
        val viewModel = createExploreViewModel(
            locationRepository = locationRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.startJourneyError)

        viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissStartNotice)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.startJourneyError)

        ongoingRepo.startResult = Result.success(Unit)
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start)
        advanceUntilIdle()
        viewModel.onSelectStop("HSL:1000103")
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.selectedStopId)
    }

    @Test
    fun finishAnswerAndDismiss_delegateToOngoingJourneyRepository() = runTest(testDispatcher) {
        val locationRepo = FakeLocationRepository()
        val ongoingRepo = FakeOngoingJourneyRepository()
        val viewModel = createExploreViewModel(
            locationRepository = locationRepo,
            ongoingJourneyRepository = ongoingRepo,
        )
        val vehicleId = LiveVehicleId(1, 401)
        val ride = Ride(
            vehicle = RideVehicle(vehicleId, TransitMode.TRAM, "HSL:1004", "4", 0, "t", LocalDate.of(2026, 12, 27)),
            stops = listOf(
                RideStop(
                    VehicleTripStop(
                        TransitLocation(
                            "HSL:1",
                            "Stop 1",
                            GeoPoint(60.17, 24.94),
                            TransitLocationKind.STOP,
                            setOf(TransitMode.TRAM),
                        ),
                        parentStation = null,
                    ),
                    1_000L,
                ),
            ),
        )
        val question = VehicleQuestion(MatchedRide(RideStatus.VERIFIED, listOf(ride)))
        val choice = VehicleChoice.Vehicles(listOf(vehicleId))

        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Finish)
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Answer(question, choice))
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissEnded)
        advanceUntilIdle()

        assertEquals(1, ongoingRepo.finishCount)
        assertEquals(listOf(question.rideStartedAtEpochMillis to choice), ongoingRepo.recordedAnswers)
        assertEquals(1, ongoingRepo.dismissCount)
    }

    @Test
    fun journeyThatEndsWhileExploreIsNotShown_isGoneOnReturnWithoutUsingLocation() = runTest(testDispatcher) {
        val tracking = OngoingJourney(
            id = "journey",
            startedAtEpochMillis = 1_000L,
            finishedAtEpochMillis = null,
            phase = OngoingJourneyPhase.TRACKING,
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
            finishedAtEpochMillis = 2_000L,
            phase = OngoingJourneyPhase.ENDED,
            acceptedJourneyId = "journey",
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
            finishedAtEpochMillis = 2_000L,
            phase = OngoingJourneyPhase.ENDED,
            acceptedJourneyId = "journey",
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
            finishedAtEpochMillis = 2_000L,
            phase = OngoingJourneyPhase.ENDED,
        )
        val viewModel = createExploreViewModel(
            ongoingJourneyRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended)),
        )
        val states = collectUiStates(viewModel)
        advanceUntilIdle()

        viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissEnded)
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
            finishedAtEpochMillis = 2_000L,
            phase = OngoingJourneyPhase.ENDED,
        )
        val locationRepository = FakeLocationRepository()
        val viewModel = createExploreViewModel(
            locationRepository = locationRepository,
            ongoingJourneyRepository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended)),
        )
        val explore = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(locationRepository.isObserved)

        repeat(2) {
            viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissEnded)
            advanceUntilIdle()
        }
        explore.cancel()
        advanceUntilIdle()

        assertFalse(locationRepository.isObserved)
    }

    @Test
    fun markingAProblem_isOfferedAndLoggedOnlyWhileReportsAreOn() = runTest(testDispatcher) {
        val consent = FakeDiagnosticsConsentRepository()
        val diagnostics = FakeDiagnostics()
        val viewModel = createExploreViewModel(
            diagnostics = diagnostics,
            diagnosticsConsentRepository = consent,
        )
        collectUiStates(viewModel)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.canMarkProblem)

        consent.setGranted(true)
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canMarkProblem)

        viewModel.onMarkProblem()
        val journey = viewModel.uiState.value.ongoingJourney
        assertEquals(listOf(DiagnosticEvent.ProblemMarked(journey?.id, "TRACKING")), diagnostics.events)

        consent.setGranted(false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.canMarkProblem)
    }
}
