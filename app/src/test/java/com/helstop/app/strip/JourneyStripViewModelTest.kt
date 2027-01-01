package com.helstop.app.strip

import com.helstop.core.data.ongoing.LocationProblemCause
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.data.ongoing.VehicleChoice
import com.helstop.core.location.LocationState
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.RideStatus
import com.helstop.core.testing.fakes.FakeLocationRepository
import com.helstop.core.testing.fakes.FakeOngoingJourneyRepository
import com.helstop.core.testing.fixtures.sampleJourneyOnBoard
import com.helstop.core.testing.fixtures.sampleVehicleQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyStripViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val betweenStops = sampleJourneyOnBoard()
    private val atStop = sampleJourneyOnBoard(currentStop = "Rautatieasema")
    private val question = sampleVehicleQuestion()
    private val repository = FakeOngoingJourneyRepository()
    private val locations = FakeLocationRepository()
    private val viewModel by lazy { JourneyStripViewModel(repository, locations) }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun withoutAJourneyThereIsNoStrip() = runTest(testDispatcher) {
        show(betweenStops)
        assertEquals("Kaisaniemenkatu", viewModel.uiState.value?.status?.title)

        repository.setState(OngoingJourneyState.None)
        runCurrent()
        assertNull(viewModel.uiState.value)
    }

    /** Android does not let the journey be tracked then, so the journey itself still says that all is well. */
    @Test
    fun withoutTheLocationPermission_theStripAsksForIt() = runTest(testDispatcher) {
        show(betweenStops)
        locations.setState(LocationState.PermissionRequired)
        runCurrent()
        assertEquals(
            OngoingJourneyStatus.LocationProblem(LocationProblemCause.NOT_ALLOWED),
            viewModel.uiState.value?.status,
        )

        locations.setState(LocationState.Locating)
        runCurrent()
        assertEquals("Kaisaniemenkatu", viewModel.uiState.value?.status?.title)

        locations.setState(LocationState.PermissionRequired)
        show(betweenStops.copy(phase = OngoingJourneyPhase.Verifying(finishedAtEpochMillis = 1L)))
        assertEquals(
            "a finished journey needs no location",
            OngoingJourneyStatus.Checking,
            viewModel.uiState.value?.status,
        )
    }

    @Test
    fun finishAtAStop_finishesAtOnce() = runTest(testDispatcher) {
        show(atStop)

        act(JourneyStripEvent.Expand)
        assertEquals(JourneyStripView.EXPANDED, view())
        act(JourneyStripEvent.Finish)

        assertEquals(1, repository.finishCount)
        assertEquals(JourneyStripView.COLLAPSED, view())
    }

    @Test
    fun finishBetweenStops_asksFirst() = runTest(testDispatcher) {
        show(betweenStops)

        act(JourneyStripEvent.Expand)
        act(JourneyStripEvent.Finish)
        assertEquals(JourneyStripView.FINISH_WARNING, view())
        assertEquals(0, repository.finishCount)

        act(JourneyStripEvent.FinishAnyway)
        assertEquals(1, repository.finishCount)
    }

    @Test
    fun theQuestionWhetherToFinish_goesAwayAtTheNextStopAndStaysAway() = runTest(testDispatcher) {
        show(betweenStops)
        act(JourneyStripEvent.Finish)
        assertEquals(JourneyStripView.FINISH_WARNING, view())

        show(atStop)
        assertEquals(JourneyStripView.COLLAPSED, view())
        show(betweenStops)
        assertEquals(JourneyStripView.COLLAPSED, view())
    }

    @Test
    fun theOpenStrip_staysOpenFromLookingToRidingOnly() = runTest(testDispatcher) {
        show(OngoingJourney("journey", 0L, OngoingJourneyPhase.Tracking()))
        act(JourneyStripEvent.Expand)

        show(betweenStops)
        assertEquals(JourneyStripView.EXPANDED, view())

        val gotOff = betweenStops.copy(
            currentVehicle = null,
            rides = betweenStops.rides.map { MatchedRide(RideStatus.VERIFIED, it.options) },
        )
        show(gotOff)
        assertTrue(viewModel.uiState.value?.status is OngoingJourneyStatus.GotOff)
        assertEquals(JourneyStripView.COLLAPSED, view())
        show(betweenStops)
        assertEquals("does not open by itself", JourneyStripView.COLLAPSED, view())
    }

    @Test
    fun aQuestionReplacesTheRideUntilItIsAnswered() = runTest(testDispatcher) {
        show(betweenStops.copy(phase = OngoingJourneyPhase.Tracking(listOf(question))))
        assertTrue(viewModel.uiState.value?.status is OngoingJourneyStatus.Asking)

        act(JourneyStripEvent.Answer(question, VehicleChoice.NotSure))

        assertEquals(listOf(question.rideStartedAtEpochMillis to VehicleChoice.NotSure), repository.recordedAnswers)
        assertEquals("Kaisaniemenkatu", viewModel.uiState.value?.status?.title)
    }

    @Test
    fun aJourneyThatDidNotCount_staysUntilItIsDismissed() = runTest(testDispatcher) {
        show(betweenStops.copy(phase = OngoingJourneyPhase.Ended.NothingVerified(60_000L)))
        assertTrue(viewModel.uiState.value?.status is OngoingJourneyStatus.NothingCounted)

        act(JourneyStripEvent.Dismiss)

        assertNull(viewModel.uiState.value)
    }

    private fun view(): JourneyStripView? = viewModel.uiState.value?.view

    private fun TestScope.show(journey: OngoingJourney) {
        if (viewModel.uiState.value == null) backgroundScope.launch { viewModel.uiState.collect {} }
        repository.setState(OngoingJourneyState.Active(journey))
        runCurrent()
    }

    private fun TestScope.act(action: JourneyStripEvent.Action) {
        viewModel.onAction(action)
        runCurrent()
    }
}
