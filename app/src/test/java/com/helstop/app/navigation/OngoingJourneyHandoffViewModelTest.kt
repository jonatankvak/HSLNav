package com.helstop.app.navigation

import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.testing.fakes.FakeOngoingJourneyRepository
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
    fun acceptedJourney_staysAliveForExploreWithoutNavigatingOrDismissingByItself() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking))
        showApp(OngoingJourneyHandoffViewModel(repository))
        assertTrue(opened.isEmpty())

        repository.setState(OngoingJourneyState.Active(accepted))
        runCurrent()

        assertTrue(opened.isEmpty())
        assertEquals(0, repository.dismissCount)
        assertEquals(OngoingJourneyState.Active(accepted), repository.state.value)
    }

    @Test
    fun requestForAcceptedJourney_opensExploreOnceAndDoesNotDismiss() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(accepted))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)

        handoff.onResultRequested()
        runCurrent()

        assertEquals(listOf("explore"), opened)
        assertEquals(0, repository.dismissCount)

        // One tap counts once even if the ongoing state updates again.
        repository.setState(OngoingJourneyState.Active(accepted.copy(isOffline = true)))
        runCurrent()
        assertEquals(listOf("explore"), opened)
    }

    @Test
    fun requestForJourneyWithoutVerifiedRides_opensExploreOnce() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(unverified))
        val handoff = OngoingJourneyHandoffViewModel(repository)
        showApp(handoff)
        assertTrue(opened.isEmpty())

        handoff.onResultRequested()
        runCurrent()
        assertEquals(listOf("explore"), opened)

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
    fun requestDuringLoading_waitsForStateAndOpensExploreWhenJourneyExists() = runTest(testDispatcher) {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val handoff = OngoingJourneyHandoffViewModel(repository)
        handoff.onResultRequested()
        showApp(handoff)
        assertTrue(opened.isEmpty())

        repository.setState(OngoingJourneyState.Active(accepted))
        runCurrent()

        assertEquals(listOf("explore"), opened)
    }

    @Test
    fun requestWithNoJourney_doesNothing() = runTest(testDispatcher) {
        val handoff = OngoingJourneyHandoffViewModel(
            FakeOngoingJourneyRepository(OngoingJourneyState.None),
        )
        showApp(handoff)

        handoff.onResultRequested()
        runCurrent()

        assertTrue(opened.isEmpty())
    }

    private fun TestScope.showApp(handoff: OngoingJourneyHandoffViewModel) = backgroundScope.launch {
        handoff.handOff(showExplore = { opened += "explore" })
    }.also { runCurrent() }
}
