package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.testing.fakes.FakeClock
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fixtures.sampleAskingPhase
import com.proj.hslnav.core.testing.fixtures.sampleJourneyWithQuestions
import com.proj.hslnav.core.testing.fixtures.sampleTramRide
import com.proj.hslnav.core.testing.fixtures.sampleVehicleQuestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FINISHED_AT = 61_000L
private const val HOUR = 60 * 60_000L

/** How the app's hosts keep the **Ongoing Journey** going and verified. Alerts are in [OngoingJourneyAlertsTest]. */
@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneyCoordinatorTest {
    private val tracking = OngoingJourney(
        id = "journey-1",
        startedAtEpochMillis = 1_000L,
        phase = OngoingJourneyPhase.Tracking(),
    )
    private val verifying = tracking.copy(phase = OngoingJourneyPhase.Verifying(FINISHED_AT))
    private val asking = tracking.copy(phase = sampleAskingPhase(listOf(sampleVehicleQuestion())))
    private val ended = tracking.copy(phase = OngoingJourneyPhase.Ended.Accepted(FINISHED_AT, journeyId = "journey-1"))
    private var now = FINISHED_AT
    private val clock = FakeClock { now }
    private val platform = FakeOngoingJourneyPlatform()

    @Test
    fun aFinishedJourneyIsVerifiedOnceOnline_andWithoutInternetWhenTheHoldIsOver() = runTest {
        val coordinator = coordinatorFor(FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking)))

        coordinator.finishFromNotification()

        val online = VerificationRequest(
            attempt = VerificationAttempt.ONLINE,
            delayMillis = 60_000L,
            needsInternet = true,
            replacesWaiting = false,
        )
        val lastAttempt = VerificationRequest(
            attempt = VerificationAttempt.LAST_ATTEMPT,
            delayMillis = MAX_HOLD_MILLIS,
            needsInternet = false,
            replacesWaiting = true,
        )
        assertEquals(listOf(online, lastAttempt), platform.requests)
    }

    @Test
    fun theLastAttemptWaitsOnlyForTheRestOfTheHold() = runTest {
        val coordinator = coordinatorFor(FakeOngoingJourneyRepository(OngoingJourneyState.Active(verifying)))
        suspend fun lastAttemptDelayAt(nowMillis: Long): Long? {
            now = nowMillis
            // Any host that finds the journey unverified schedules the work again.
            coordinator.onServiceForegroundDenied(isLatestStart = { true })
            return platform.waitingWork[VerificationAttempt.LAST_ATTEMPT]?.delayMillis
        }

        assertEquals(MAX_HOLD_MILLIS - 6 * HOUR, lastAttemptDelayAt(FINISHED_AT + 6 * HOUR))
        assertEquals("the hold is over", 0L, lastAttemptDelayAt(FINISHED_AT + MAX_HOLD_MILLIS + 60_000L))
        assertEquals("the clock was moved back", MAX_HOLD_MILLIS, lastAttemptDelayAt(FINISHED_AT - 60_000L))
    }

    @Test
    fun keepRunningIgnoresLoading_startsHostOnlyWithPermission_andVerifiesInForeground() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val coordinator = coordinatorFor(repository)
        platform.hasLocationPermission = false
        coordinator.onForegroundStarted()

        backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()
        assertEquals("the saved journey may still need its work", 0, platform.cancelVerificationCount)

        repository.setState(OngoingJourneyState.Active(tracking))
        runCurrent()
        assertEquals(0, platform.startTrackingHostCount)
        assertEquals(1, platform.cancelVerificationCount)

        repository.setState(OngoingJourneyState.Active(verifying))
        runCurrent()
        assertEquals(1, repository.verifyCount)
        assertEquals(VerificationAttempt.entries.toSet(), platform.waitingWork.keys)

        platform.hasLocationPermission = true
        repository.setState(OngoingJourneyState.Active(tracking.copy(id = "journey-2")))
        runCurrent()
        assertEquals(1, platform.startTrackingHostCount)
        assertTrue(platform.waitingWork.isEmpty())
    }

    @Test
    fun comingBackToTheAppTriesAgainToSaveAJourneyThatHasEnded() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val coordinator = coordinatorFor(repository)

        repeat(2) {
            val onScreen = backgroundScope.launch { coordinator.keepRunning() }
            runCurrent()
            onScreen.cancel()
        }

        assertEquals(2, repository.verifyCount)
    }

    @Test
    fun aDismissedJourneyIsCheckedOnceMoreInCaseItWasNotDeleted() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.None)
        val coordinator = coordinatorFor(repository)

        backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()

        assertEquals(1, repository.verifyCount)
    }

    @Test
    fun notificationAnswerIsPassedOn_andItsQuestionDisappears() = runTest {
        val withQuestion = sampleJourneyWithQuestions(
            undecided = listOf(listOf(sampleTramRide("4", "A", "B"), sampleTramRide("7", "A", "C"))),
        )
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(withQuestion))
        val coordinator = coordinatorFor(repository)
        coordinator.onForegroundStopped(isChangingConfigurations = false)
        val rideStartedAt = checkNotNull(platform.questionOnScreen).question.rideStartedAtEpochMillis

        val choice = VehicleChoice.Vehicles(listOf(LiveVehicleId(40, 4)))
        coordinator.answerFromNotification(rideStartedAt, choice)

        assertEquals(listOf(rideStartedAt to choice), repository.recordedAnswers)
        assertNull(platform.questionOnScreen)
    }

    @Test
    fun onServiceForegroundDeniedShowsPausedOnlyWhenTrackingAndLatestStart() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val coordinator = coordinatorFor(repository)

        val deniedJob = launch { coordinator.onServiceForegroundDenied(isLatestStart = { true }) }
        runCurrent()
        assertFalse(platform.isPausedOnScreen)

        repository.setState(OngoingJourneyState.Active(tracking))
        deniedJob.join()
        assertTrue(platform.isPausedOnScreen)

        coordinator.onForegroundStarted()
        assertFalse(platform.isPausedOnScreen)

        coordinator.onServiceForegroundDenied(isLatestStart = { false })
        assertFalse("a newer start decides", platform.isPausedOnScreen)

        repository.setState(OngoingJourneyState.Active(verifying))
        coordinator.onServiceForegroundDenied(isLatestStart = { true })
        assertFalse("WorkManager verifies it instead", platform.isPausedOnScreen)
        assertEquals(VerificationAttempt.entries.toSet(), platform.waitingWork.keys)
    }

    @Test
    fun runTrackingUpdatesNotificationSchedulesFallbackWork_andShowsTheRevealOnCompletion() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(tracking))
        val enterVerifying = CompletableDeferred<Unit>()
        val finishRun = CompletableDeferred<Unit>()
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onRun = {
                    enterVerifying.await()
                    state.value = OngoingJourneyState.Active(verifying)
                    finishRun.await()
                    state.value = OngoingJourneyState.Active(ended)
                },
            ),
        )

        val trackingJob = launch { assertEquals(ended, coordinator.runTracking()) }
        runCurrent()
        assertEquals(listOf(tracking), platform.shownOngoing)
        assertTrue(platform.waitingWork.isEmpty())

        enterVerifying.complete(Unit)
        runCurrent()
        assertEquals(listOf(tracking, verifying), platform.shownOngoing)
        assertEquals(VerificationAttempt.entries.toSet(), platform.waitingWork.keys)

        finishRun.complete(Unit)
        trackingJob.join()
        assertTrue(platform.waitingWork.isEmpty())
        assertEquals(ended, platform.revealOnScreen)
    }

    @Test
    fun verifyInBackgroundSkipsLeftoverWorkWithoutShowingTheRevealAgain() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))

        assertFalse(coordinatorFor(repository).verifyInBackground())

        assertEquals(0, repository.verifyCount)
        assertTrue(platform.shownReveals.isEmpty())
        assertTrue(platform.requests.isEmpty())
    }

    @Test
    fun verifyInBackgroundRetriesWithoutReplacingWork_andCancelsWorkOnceEnded() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        var canEnd = false
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onVerify = { if (canEnd) state.value = OngoingJourneyState.Active(ended) },
            ),
        )

        assertTrue(coordinator.verifyInBackground())
        assertTrue(platform.requests.isEmpty())
        assertEquals(0, platform.cancelVerificationCount)
        assertNull(platform.revealOnScreen)

        canEnd = true
        assertFalse(coordinator.verifyInBackground())
        assertEquals(1, platform.cancelVerificationCount)
        assertEquals(ended, platform.revealOnScreen)
    }

    @Test
    fun verifyInBackgroundStillCancelsWorkAndShowsTheRevealWhenCancelledAfterSavingResult() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onVerify = {
                    state.value = OngoingJourneyState.Active(ended)
                    throw CancellationException("WorkManager stopped worker right after saving")
                },
            ),
        )

        val thrown = runCatching { coordinator.verifyInBackground() }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertEquals(1, platform.cancelVerificationCount)
        assertEquals(ended, platform.revealOnScreen)
    }

    @Test
    fun verifyInBackgroundPreservesWorkOnCancelWhileVerifying_andCancelsWorkOnAsking() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        var isStopped = true
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onVerify = {
                    if (isStopped) throw CancellationException("Stopped while still verifying")
                    state.value = OngoingJourneyState.Active(asking)
                },
            ),
        )

        val thrown = runCatching { coordinator.verifyInBackground() }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertTrue(platform.requests.isEmpty())
        assertEquals(0, platform.cancelVerificationCount)

        isStopped = false
        assertFalse(coordinator.verifyInBackground())
        assertEquals(1, platform.cancelVerificationCount)
    }

    @Test
    fun keepRunningDeduplicatesSamePhaseAndCancelsVerifyOnPhaseChange() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(tracking))
        var isVerifyCancelled = false
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onVerify = {
                    try {
                        awaitCancellation()
                    } finally {
                        isVerifyCancelled = true
                    }
                },
            ),
        )
        coordinator.onForegroundStarted()

        backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()
        state.value = OngoingJourneyState.Active(tracking.copy(isOffline = true))
        runCurrent()
        val withQuestion = OngoingJourneyPhase.Tracking(listOf(sampleVehicleQuestion()))
        state.value = OngoingJourneyState.Active(tracking.copy(phase = withQuestion))
        runCurrent()
        assertEquals(1, platform.startTrackingHostCount)
        assertEquals(1, platform.cancelVerificationCount)

        state.value = OngoingJourneyState.Active(verifying)
        runCurrent()
        assertFalse(isVerifyCancelled)
        state.value = OngoingJourneyState.Active(asking)
        runCurrent()
        assertTrue(isVerifyCancelled)
    }

    @Test
    fun keepRunningShowsTheRevealAndCancelsWorkWhenCancelledAfterNonCancellableCommit() = runTest {
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        val coordinator = coordinatorFor(
            ScriptedOngoingJourneyRepository(
                stateFlow = state,
                onVerify = {
                    try {
                        awaitCancellation()
                    } finally {
                        // As when the result is still saved while the player leaves the app.
                        state.value = OngoingJourneyState.Active(ended)
                    }
                },
            ),
        )
        coordinator.onForegroundStarted()
        val keepJob = backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()
        assertEquals(VerificationAttempt.entries.toSet(), platform.waitingWork.keys)

        coordinator.onForegroundStopped(isChangingConfigurations = false)
        keepJob.cancel()
        keepJob.join()

        assertEquals(ended, platform.revealOnScreen)
        assertTrue(platform.waitingWork.isEmpty())
    }

    @Test
    fun runTrackingThatIsCancelledKeepsTheWorkAndTheQuestionOnlyWhileTheJourneyIsNotLoaded() = runTest {
        // Still on the screen from before Android closed the app.
        coordinatorFor(FakeOngoingJourneyRepository(OngoingJourneyState.Active(asking)))
            .onForegroundStopped(isChangingConfigurations = false)
        val state = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)
        val coordinator = coordinatorFor(ScriptedOngoingJourneyRepository(state, onRun = { awaitCancellation() }))

        val loadingJob = launch { coordinator.runTracking() }
        runCurrent()
        loadingJob.cancel()
        advanceUntilIdle()
        assertEquals(0, platform.cancelVerificationCount)
        assertNotNull(platform.questionOnScreen)

        state.value = OngoingJourneyState.Active(tracking)
        val activeJob = launch { coordinator.runTracking() }
        runCurrent()
        activeJob.cancel()
        advanceUntilIdle()
        assertEquals(1, platform.cancelVerificationCount)
        assertNull(platform.questionOnScreen)
    }

    private fun coordinatorFor(repository: OngoingJourneyRepository) =
        OngoingJourneyCoordinator(repository, platform, clock)
}
