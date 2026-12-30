package com.proj.hslnav.navigation

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fixtures.sampleVehicleQuestion
import kotlinx.coroutines.CompletableDeferred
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
class OngoingJourneyHandoffViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val tracking = OngoingJourney(
        id = "journey",
        startedAtEpochMillis = 1_000L,
        phase = OngoingJourneyPhase.Tracking(),
    )
    private val unverified = tracking.copy(phase = OngoingJourneyPhase.Ended.NothingVerified(2_000L))
    private val accepted = tracking.copy(phase = OngoingJourneyPhase.Ended.Accepted(2_000L, "journey"))

    /** Where the app went, in order. */
    private val opened = mutableListOf<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun acceptedJourney_opensItsRevealAndIsDismissed() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking))
        showApp(OngoingJourneyHandoffViewModel(repository))
        assertTrue(opened.isEmpty())

        repository.setState(OngoingJourneyState.Active(accepted))
        runCurrent()

        assertEquals(listOf("reveal journey []"), opened)
        assertEquals(1, repository.dismissCount)
        assertEquals(OngoingJourneyState.None, repository.state.value)
    }

    @Test
    fun droppedRides_areExplainedOnceInTheReveal() = runTest(testDispatcher) {
        val rejected = listOf(
            RejectedRide(null, RideRejectionReason.NO_LATER_STOP, 1L, 2L),
            RejectedRide(null, RideRejectionReason.NO_LATER_STOP, 3L, 4L),
        )
        val withDroppedRides = tracking.copy(
            phase = OngoingJourneyPhase.Ended.Accepted(2_000L, "journey", rejected),
        )
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(withDroppedRides))
        showApp(OngoingJourneyHandoffViewModel(repository))

        assertEquals(listOf("reveal journey [Did not reach a later stop on the vehicle]"), opened)
    }

    @Test
    fun recreatingTheActivityBeforeTheDismissalIsDone_doesNotOpenTheRevealAgain() = runTest(testDispatcher) {
        val repository = SlowlyDismissingRepository(FakeOngoingJourneyRepository(OngoingJourneyState.Active(accepted)))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        val firstActivity = showApp(handoff)
        firstActivity.cancel()
        runCurrent()

        showApp(handoff)
        handoff.onResultRequested()
        runCurrent()
        assertEquals(OngoingJourneyState.Active(accepted), repository.state.value)
        repository.canDismiss.complete(Unit)
        runCurrent()

        assertEquals(OngoingJourneyState.None, repository.state.value)
        assertEquals(listOf("reveal journey []"), opened)
    }

    @Test
    fun nextAcceptedJourney_opensItsOwnReveal() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(accepted))
        showApp(OngoingJourneyHandoffViewModel(repository))

        val next = OngoingJourney("next", 3_000L, OngoingJourneyPhase.Ended.Accepted(4_000L, "next"))
        repository.setState(OngoingJourneyState.Active(next))
        runCurrent()

        assertEquals(listOf("reveal journey []", "reveal next []"), opened)
    }

    @Test
    fun journeyWithoutVerifiedRides_staysForExploreAndOpensItOnlyOnRequest() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(unverified))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)
        assertTrue(opened.isEmpty())

        handoff.onResultRequested()
        runCurrent()
        assertEquals(listOf("explore"), opened)

        // One tap counts once.
        repository.setState(OngoingJourneyState.Active(unverified.copy(isOffline = true)))
        runCurrent()
        assertEquals(listOf("explore"), opened)
        assertEquals(0, repository.dismissCount)
    }

    @Test
    fun questionNotification_opensExploreWhileTheJourneyGoesOn() = runTest(testDispatcher) {
        val handoff = OngoingJourneyHandoffViewModel(
            FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking)),
        )
        showApp(handoff)

        handoff.onResultRequested()
        runCurrent()

        assertEquals(listOf("explore"), opened)
    }

    @Test
    fun requestForAnAcceptedJourney_waitsForLoadingAndOpensOnlyTheReveal() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val handoff = OngoingJourneyHandoffViewModel(repository)
        handoff.onResultRequested()
        showApp(handoff)
        assertTrue(opened.isEmpty())

        repository.setState(OngoingJourneyState.Active(accepted))
        runCurrent()

        assertEquals(listOf("reveal journey []"), opened)
    }

    @Test
    fun requestForANonAcceptedJourney_waitsForLoadingAndOpensExplore() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val handoff = OngoingJourneyHandoffViewModel(repository)
        handoff.onResultRequested()
        showApp(handoff)
        assertTrue(opened.isEmpty())

        repository.setState(OngoingJourneyState.Active(unverified))
        runCurrent()

        assertEquals(listOf("explore"), opened)
    }

    @Test
    fun requestAfterTheRevealOpened_doesNotLeaveIt() = runTest(testDispatcher) {
        // Android can start the activity before it delivers the tapped notification.
        val handoff = OngoingJourneyHandoffViewModel(
            FakeOngoingJourneyRepository(OngoingJourneyState.Active(accepted)),
        )
        showApp(handoff)

        handoff.onResultRequested()
        runCurrent()

        assertEquals(listOf("reveal journey []"), opened)
    }

    @Test
    fun openQuestion_promptsUntilItIsAnsweredWithoutLeavingTheTab() = runTest(testDispatcher) {
        val question = sampleVehicleQuestion()
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)
        collectPrompt(handoff)
        assertNull(handoff.prompt.value)

        repository.setState(
            OngoingJourneyState.Active(tracking.copy(phase = OngoingJourneyPhase.Tracking(listOf(question)))),
        )
        runCurrent()
        assertEquals(
            OngoingJourneyPrompt.Question("Tram 4 or tram 10?", isBeforeReveal = false),
            handoff.prompt.value,
        )

        repository.setState(
            OngoingJourneyState.Active(tracking.copy(phase = OngoingJourneyPhase.Asking(2_000L, question))),
        )
        runCurrent()
        assertEquals(
            OngoingJourneyPrompt.Question("Tram 4 or tram 10?", isBeforeReveal = true),
            handoff.prompt.value,
        )
        assertTrue(opened.isEmpty())

        repository.answer(question.rideStartedAtEpochMillis, VehicleChoice.NotSure)
        runCurrent()
        assertNull(handoff.prompt.value)
    }

    @Test
    fun journeyWithoutVerifiedRides_promptsUntilItIsDismissed() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(unverified))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)
        collectPrompt(handoff)
        assertEquals(OngoingJourneyPrompt.NothingVerified, handoff.prompt.value)
        assertTrue(opened.isEmpty())

        repository.dismiss()
        runCurrent()
        assertNull(handoff.prompt.value)
    }

    @Test
    fun acceptedJourney_neverPrompts() = runTest(testDispatcher) {
        val repository = SlowlyDismissingRepository(FakeOngoingJourneyRepository(OngoingJourneyState.Active(accepted)))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)
        collectPrompt(handoff)

        assertEquals(OngoingJourneyState.Active(accepted), repository.state.value)
        assertNull(handoff.prompt.value)
    }

    private fun TestScope.collectPrompt(handoff: OngoingJourneyHandoffViewModel) {
        backgroundScope.launch { handoff.prompt.collect {} }
        runCurrent()
    }

    private fun TestScope.showApp(handoff: OngoingJourneyHandoffViewModel) = backgroundScope.launch {
        handoff.handOff(
            openReveal = { journeyId, droppedRideNotes -> opened += "reveal $journeyId $droppedRideNotes" },
            showExplore = { opened += "explore" },
        )
    }.also { runCurrent() }

    private class SlowlyDismissingRepository(
        private val delegate: FakeOngoingJourneyRepository,
    ) : OngoingJourneyRepository by delegate {
        val canDismiss = CompletableDeferred<Unit>()

        override suspend fun dismiss() {
            canDismiss.await()
            delegate.dismiss()
        }
    }
}
