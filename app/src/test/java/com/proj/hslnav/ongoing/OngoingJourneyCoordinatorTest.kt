package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fixtures.sampleAskingPhase
import com.proj.hslnav.core.testing.fixtures.sampleVehicleQuestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OngoingJourneyCoordinatorTest {
    private val tracking = OngoingJourney(
        id = "journey-1",
        startedAtEpochMillis = 1_000L,
        phase = OngoingJourneyPhase.Tracking(),
    )
    private val verifying = tracking.copy(phase = OngoingJourneyPhase.Verifying(finishedAtEpochMillis = 61_000L))
    private val asking = tracking.copy(phase = sampleAskingPhase(listOf(sampleVehicleQuestion())))
    private val ended = tracking.copy(
        phase = OngoingJourneyPhase.Ended.Accepted(finishedAtEpochMillis = 61_000L, journeyId = "journey-1"),
    )

    @Test
    fun foregroundLifecycleClearsOnStart_ignoresConfigChange_andSyncsAlertsOnBackground() {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        coordinator.onForegroundStarted()
        assertEquals(1, platform.clearPausedCount)
        assertEquals(1, platform.clearAlertsCount)
        assertTrue(platform.alertSyncs.isEmpty())

        coordinator.onForegroundStopped(isChangingConfigurations = true)
        assertTrue(platform.alertSyncs.isEmpty())

        coordinator.onForegroundStopped(isChangingConfigurations = false)
        assertEquals(listOf(ended to false), platform.alertSyncs)
    }

    @Test
    fun keepRunningIgnoresLoading_startsHostOnlyWithPermission_andVerifiesInForeground() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val platform = FakeOngoingJourneyPlatform(hasLocationPermission = false)
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        val job = backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()

        // Loading must never cancel queued WorkManager jobs.
        assertTrue(platform.workSyncs.isEmpty())

        repository.setState(OngoingJourneyState.Active(tracking))
        runCurrent()
        assertEquals(0, platform.startTrackingHostCount)
        assertEquals(listOf(tracking), platform.workSyncs)

        // Transitioning to Verifying triggers foreground verification; leaving to Tracking starts host when permitted.
        repository.setState(OngoingJourneyState.Active(verifying))
        runCurrent()
        assertEquals(1, repository.verifyCount)
        assertEquals(listOf(tracking, verifying), platform.workSyncs)

        platform.hasLocationPermission = true
        repository.setState(OngoingJourneyState.Active(tracking.copy(id = "journey-2")))
        runCurrent()
        assertEquals(1, platform.startTrackingHostCount)

        job.cancel()
    }

    @Test
    fun comingBackToTheAppTriesAgainToSaveAJourneyThatHasEnded() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val coordinator = OngoingJourneyCoordinator(repository, FakeOngoingJourneyPlatform())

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
        val coordinator = OngoingJourneyCoordinator(repository, FakeOngoingJourneyPlatform())

        backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()

        assertEquals(1, repository.verifyCount)
    }

    @Test
    fun notificationActionsDelegateToRepositoryAndSyncWorkAndAlerts() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(tracking))
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        coordinator.finishFromNotification()
        assertEquals(1, repository.finishCount)
        val afterFinish = repository.state.value.let { (it as OngoingJourneyState.Active).journey }
        assertEquals(listOf(afterFinish), platform.workSyncs)
        assertEquals(listOf(afterFinish to false), platform.alertSyncs)

        coordinator.onForegroundStarted()
        val choice = VehicleChoice.Vehicles(listOf(LiveVehicleId(40, 4)))
        coordinator.answerFromNotification(rideStartedAtEpochMillis = 5_000L, choice = choice)
        assertEquals(listOf(5_000L to choice), repository.recordedAnswers)
        assertEquals(afterFinish to true, platform.alertSyncs.last())
    }

    @Test
    fun onServiceForegroundDeniedShowsPausedOnlyWhenTrackingAndLatestStart() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Loading)
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        val deniedJob = launch { coordinator.onServiceForegroundDenied(isLatestStart = { true }) }
        runCurrent()
        assertEquals(0, platform.showPausedCount)

        repository.setState(OngoingJourneyState.Active(tracking))
        advanceUntilIdle()
        deniedJob.join()
        assertEquals(1, platform.showPausedCount)
        assertEquals(listOf(tracking), platform.workSyncs)

        // Stale startId must not show paused notification.
        coordinator.onServiceForegroundDenied(isLatestStart = { false })
        assertEquals(1, platform.showPausedCount)

        // Finished journey is verified by WorkManager, never marked paused.
        repository.setState(OngoingJourneyState.Active(verifying))
        coordinator.onServiceForegroundDenied(isLatestStart = { true })
        assertEquals(1, platform.showPausedCount)
        assertEquals(verifying, platform.workSyncs.last())
    }

    @Test
    fun runTrackingUpdatesNotificationSyncsFallbackWorkAndFlushesOnCompletion() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(tracking))
        val enterVerifying = CompletableDeferred<Unit>()
        val finishRun = CompletableDeferred<Unit>()
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onRun = {
                enterVerifying.await()
                stateFlow.value = OngoingJourneyState.Active(verifying)
                finishRun.await()
                stateFlow.value = OngoingJourneyState.Active(ended)
            },
        )
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        val trackingJob = launch { coordinator.runTracking() }
        runCurrent()
        assertEquals(listOf(tracking), platform.ongoingUpdates)

        enterVerifying.complete(Unit)
        runCurrent()
        assertEquals(listOf(tracking, verifying), platform.ongoingUpdates)
        assertEquals(listOf(verifying), platform.workSyncs)

        finishRun.complete(Unit)
        advanceUntilIdle()
        trackingJob.join()

        assertEquals(ended, platform.workSyncs.last())
        assertEquals(ended to false, platform.alertSyncs.last())
    }

    @Test
    fun verifyInBackgroundSkipsLeftoverWorkWithoutPostingAlerts() = runTest {
        val repository = FakeOngoingJourneyRepository(OngoingJourneyState.Active(ended))
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        assertFalse(coordinator.verifyInBackground())
        assertEquals(0, repository.verifyCount)
        assertTrue(platform.alertSyncs.isEmpty())
        assertTrue(platform.workSyncs.isEmpty())
    }

    @Test
    fun verifyInBackgroundRetriesWithoutReplacingWork_andCancelsWorkOnceEnded() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        var transitionToEnded = false
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onVerify = {
                if (transitionToEnded) stateFlow.value = OngoingJourneyState.Active(ended)
            },
        )
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        // Still Verifying -> retry, sync alerts, do not re-enqueue/replace WorkManager requests.
        assertTrue(coordinator.verifyInBackground())
        assertTrue(platform.workSyncs.isEmpty())
        assertEquals(listOf(verifying to false), platform.alertSyncs)

        // Moves to ENDED -> succeed, cancel sibling WorkManager jobs, and sync reveal alert.
        transitionToEnded = true
        assertFalse(coordinator.verifyInBackground())
        assertEquals(listOf(ended), platform.workSyncs)
        assertEquals(ended to false, platform.alertSyncs.last())
    }

    @Test
    fun verifyInBackgroundStillCancelsWorkAndSyncsAlertsWhenCancelledAfterSavingResult() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onVerify = {
                stateFlow.value = OngoingJourneyState.Active(ended)
                throw CancellationException("WorkManager stopped worker right after saving")
            },
        )
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        val thrown = runCatching { coordinator.verifyInBackground() }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertEquals(listOf(ended), platform.workSyncs)
        assertEquals(listOf(ended to false), platform.alertSyncs)
    }

    @Test
    fun keepRunningDeduplicatesSamePhaseAndCancelsVerifyOnPhaseChange() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(tracking))
        var verifyCancelled = false
        val holdVerify = CompletableDeferred<Unit>()
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onVerify = {
                try {
                    holdVerify.await()
                } catch (cancelled: CancellationException) {
                    verifyCancelled = true
                    throw cancelled
                }
            },
        )
        val platform = FakeOngoingJourneyPlatform(hasLocationPermission = true)
        val coordinator = OngoingJourneyCoordinator(repository, platform)
        coordinator.onForegroundStarted()

        val keepJob = backgroundScope.launch { coordinator.keepRunning() }
        runCurrent()
        assertEquals(1, platform.startTrackingHostCount)
        assertEquals(1, platform.workSyncs.size)

        // Repeated same-phase emission (e.g., offline or question update) must not re-start host or re-sync work.
        stateFlow.value = OngoingJourneyState.Active(tracking.copy(isOffline = true))
        runCurrent()
        val withQuestion = OngoingJourneyPhase.Tracking(listOf(sampleVehicleQuestion()))
        stateFlow.value = OngoingJourneyState.Active(tracking.copy(phase = withQuestion))
        runCurrent()
        assertEquals(1, platform.startTrackingHostCount)
        assertEquals(1, platform.workSyncs.size)

        // Entering Verifying launches verify(); moving to Asking cancels the in-flight verifyJob.
        stateFlow.value = OngoingJourneyState.Active(verifying)
        runCurrent()
        assertFalse(verifyCancelled)
        stateFlow.value = OngoingJourneyState.Active(asking)
        runCurrent()
        assertTrue(verifyCancelled)

        keepJob.cancel()
    }

    @Test
    fun keepRunningFlushesAlertsAndWorkWhenCancelledAfterNonCancellableCommit() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        val verifyStarted = CompletableDeferred<Unit>()
        val holdVerify = CompletableDeferred<Unit>()
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onVerify = {
                verifyStarted.complete(Unit)
                try {
                    holdVerify.await()
                } catch (cancelled: CancellationException) {
                    // Simulate NonCancellable DB commit finishing right as the activity backgrounds.
                    stateFlow.value = OngoingJourneyState.Active(ended)
                    throw cancelled
                }
            },
        )
        val platform = FakeOngoingJourneyPlatform(hasLocationPermission = true)
        val coordinator = OngoingJourneyCoordinator(repository, platform)
        coordinator.onForegroundStarted()

        val keepJob = backgroundScope.launch { coordinator.keepRunning() }
        verifyStarted.await()
        coordinator.onForegroundStopped(isChangingConfigurations = false)
        keepJob.cancel()
        keepJob.join()

        assertEquals(ended to false, platform.alertSyncs.last())
        assertEquals(ended, platform.workSyncs.last())
    }

    @Test
    fun verifyInBackgroundPreservesWorkOnCancelWhileVerifying_andCancelsWorkOnAsking() = runTest {
        val stateFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(verifying))
        var shouldCancel = true
        val repository = ScriptedOngoingJourneyRepository(
            stateFlow = stateFlow,
            onVerify = {
                if (shouldCancel) {
                    throw CancellationException("Stopped while still verifying")
                }
                stateFlow.value = OngoingJourneyState.Active(asking)
            },
        )
        val platform = FakeOngoingJourneyPlatform()
        val coordinator = OngoingJourneyCoordinator(repository, platform)

        val thrown = runCatching { coordinator.verifyInBackground() }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
        assertTrue(platform.workSyncs.isEmpty())
        assertEquals(listOf(verifying to false), platform.alertSyncs)

        shouldCancel = false
        assertFalse(coordinator.verifyInBackground())
        assertEquals(listOf(asking), platform.workSyncs)
        assertEquals(asking to false, platform.alertSyncs.last())
    }

    @Test
    fun runTrackingGuardsLoadingOnCancel_andSuppressesAlertsWhileForegrounded() = runTest {
        val loadingFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Loading)
        val neverFinishes = CompletableDeferred<Unit>()
        val loadingRepo = ScriptedOngoingJourneyRepository(
            stateFlow = loadingFlow,
            onRun = { neverFinishes.await() },
        )
        val loadingPlatform = FakeOngoingJourneyPlatform()
        val loadingCoordinator = OngoingJourneyCoordinator(loadingRepo, loadingPlatform)

        val loadingJob = launch { loadingCoordinator.runTracking() }
        runCurrent()
        loadingJob.cancel()
        advanceUntilIdle()
        assertTrue(loadingPlatform.workSyncs.isEmpty())
        assertTrue(loadingPlatform.alertSyncs.isEmpty())

        // Foregrounded tracking passes isInForeground = true and flushes on mid-tracking cancellation.
        val activeFlow = MutableStateFlow<OngoingJourneyState>(OngoingJourneyState.Active(tracking))
        val activeRepo = ScriptedOngoingJourneyRepository(
            stateFlow = activeFlow,
            onRun = { neverFinishes.await() },
        )
        val activePlatform = FakeOngoingJourneyPlatform()
        val activeCoordinator = OngoingJourneyCoordinator(activeRepo, activePlatform)
        activeCoordinator.onForegroundStarted()

        val activeJob = launch { activeCoordinator.runTracking() }
        runCurrent()
        assertEquals(listOf(tracking to true), activePlatform.alertSyncs)

        activeJob.cancel()
        advanceUntilIdle()
        assertEquals(tracking to true, activePlatform.alertSyncs.last())
        assertEquals(listOf(tracking), activePlatform.workSyncs)
    }

    private class FakeOngoingJourneyPlatform(
        var hasLocationPermission: Boolean = true,
    ) : OngoingJourneyPlatform {
        var startTrackingHostCount: Int = 0
        var clearAlertsCount: Int = 0
        var showPausedCount: Int = 0
        var clearPausedCount: Int = 0
        val workSyncs: MutableList<OngoingJourney?> = mutableListOf()
        val ongoingUpdates: MutableList<OngoingJourney> = mutableListOf()
        val alertSyncs: MutableList<Pair<OngoingJourney?, Boolean>> = mutableListOf()

        override fun hasLocationAccess(): Boolean = hasLocationPermission

        override fun startTrackingHost() {
            startTrackingHostCount += 1
        }

        override fun syncVerificationWork(journey: OngoingJourney?) {
            workSyncs += journey
        }

        override fun updateOngoingNotification(journey: OngoingJourney) {
            ongoingUpdates += journey
        }

        override fun syncAlerts(journey: OngoingJourney?, isInForeground: Boolean) {
            alertSyncs += journey to isInForeground
        }

        override fun clearAlerts() {
            clearAlertsCount += 1
        }

        override fun showPausedNotification() {
            showPausedCount += 1
        }

        override fun clearPausedNotification() {
            clearPausedCount += 1
        }
    }

    private class ScriptedOngoingJourneyRepository(
        stateFlow: MutableStateFlow<OngoingJourneyState>,
        private val onRun: suspend () -> Unit = {},
        private val onVerify: suspend () -> Unit = {},
    ) : OngoingJourneyRepository {
        override val state: StateFlow<OngoingJourneyState> = stateFlow.asStateFlow()

        override suspend fun start(): Result<Unit> = Result.success(Unit)

        override suspend fun finish() = Unit

        override suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) = Unit

        override suspend fun dismiss() = Unit

        override suspend fun run() = onRun()

        override suspend fun verify() = onVerify()
    }
}
