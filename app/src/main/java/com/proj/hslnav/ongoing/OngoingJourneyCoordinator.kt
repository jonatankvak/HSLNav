package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.isInSamePhaseAs
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/**
 * Coordinates the **Ongoing Journey** across the app's Android hosts (activity, foreground host,
 * notification receiver, and WorkManager worker). It decides which notifications change, which of
 * them make a sound, and when a finished journey is verified in the background.
 */
@Singleton
class OngoingJourneyCoordinator @Inject constructor(
    private val repository: OngoingJourneyRepository,
    private val platform: OngoingJourneyPlatform,
    private val clock: DeviceClock,
) {
    private val alerts = OngoingJourneyAlerts(platform, ::currentJourney)

    val currentJourney: OngoingJourney?
        get() = repository.state.value.journeyOrNull

    fun onForegroundStarted() {
        platform.clear(OngoingJourneyAlert.PAUSED)
        alerts.setInForeground(true)
    }

    fun onForegroundStopped(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        alerts.setInForeground(false)
    }

    /**
     * Shows the notification that the foreground host starts with. Going through here keeps
     * [runTracking] from posting the same one again.
     *
     * @param show gets null while the journey is still being loaded. It may throw when Android
     * refuses to start the host.
     */
    fun showInitialNotification(show: (OngoingJourney?) -> Unit) = alerts.showInitialNotification(show)

    /** Collect only while the app is on screen: Android refuses to start the foreground host otherwise. */
    suspend fun keepRunning() = coroutineScope {
        var verifyJob: Job? = null
        repository.state
            .filterNot { it is OngoingJourneyState.Loading }
            .map { it.journeyOrNull }
            .distinctUntilChanged { old, new -> old.isInSamePhaseAs(new) }
            .collect { journey ->
                platform.clear(OngoingJourneyAlert.PAUSED)
                alerts.sync()
                verifyJob?.cancel()
                verifyJob = null
                syncVerificationWork(journey)
                when (journey?.phase) {
                    is OngoingJourneyPhase.Tracking -> if (platform.hasLocationAccess()) platform.startTrackingHost()
                    is OngoingJourneyPhase.Verifying -> verifyJob = launch {
                        try {
                            repository.verify()
                        } finally {
                            val latest = currentJourney
                            if (latest?.phase !is OngoingJourneyPhase.Verifying) {
                                alerts.sync()
                                syncVerificationWork(latest)
                            }
                        }
                    }
                    // Only saves again what a full phone could not hold when the journey ended.
                    is OngoingJourneyPhase.Asking, is OngoingJourneyPhase.Ended, null ->
                        verifyJob = launch { repository.verify() }
                }
            }
    }

    /** Handles the notification Finish button. Works even after Android closed the app. */
    suspend fun finishFromNotification() {
        repository.finish()
        syncSideEffects()
    }

    /** Handles a notification vehicle-question button. Works even after Android closed the app. */
    suspend fun answerFromNotification(rideStartedAtEpochMillis: Long, choice: VehicleChoice) {
        repository.answer(rideStartedAtEpochMillis, choice)
        syncSideEffects()
    }

    /**
     * Called when Android refused to move the tracking host to the foreground. A finished journey
     * is not paused: WorkManager verifies it instead.
     */
    suspend fun onServiceForegroundDenied(isLatestStart: () -> Boolean) {
        val journey = repository.state.first { it !is OngoingJourneyState.Loading }.journeyOrNull
        syncVerificationWork(journey)
        if (journey?.phase is OngoingJourneyPhase.Tracking && isLatestStart()) {
            platform.showPaused()
        }
    }

    /**
     * Runs the active **Ongoing Journey** while keeping its notification, alerts, and fallback
     * verification work up to date. Returns the latest journey once tracking/verifying finishes.
     */
    suspend fun runTracking(): OngoingJourney? {
        try {
            coroutineScope {
                launch {
                    repository.state.mapNotNull { it.journeyOrNull }.collect {
                        alerts.updateOngoing()
                        alerts.sync()
                    }
                }
                launch {
                    // In case Android closes the app before the journey is verified here.
                    val finished = repository.state
                        .mapNotNull { it.journeyOrNull }
                        .first { it.phase is OngoingJourneyPhase.Verifying }
                    syncVerificationWork(finished)
                }
                repository.run()
                coroutineContext.cancelChildren()
            }
        } finally {
            syncSideEffects()
        }
        return currentJourney
    }

    /**
     * Verifies a finished **Ongoing Journey** from WorkManager. Returns true while the journey
     * still needs verification (so WorkManager should retry), and false once it has moved on.
     */
    suspend fun verifyInBackground(): Boolean {
        val initialState = repository.state.first { it !is OngoingJourneyState.Loading }
        // Otherwise work that is left over would show the same result again.
        if (initialState.journeyOrNull?.phase !is OngoingJourneyPhase.Verifying) return false
        try {
            repository.verify()
        } finally {
            val journey = currentJourney
            alerts.sync()
            // Cancel sibling WorkManager requests once verification leaves Verifying; while still
            // Verifying, let WorkManager keep its retry backoff without replacing LAST_ATTEMPT.
            if (journey?.phase !is OngoingJourneyPhase.Verifying) {
                syncVerificationWork(journey)
            }
        }
        return currentJourney?.phase is OngoingJourneyPhase.Verifying
    }

    private fun syncSideEffects() {
        val state = repository.state.value
        if (state is OngoingJourneyState.Loading) return
        val journey = state.journeyOrNull
        alerts.sync()
        syncVerificationWork(journey)
    }

    /** Schedules the work while [journey] still has to be verified, and cancels it otherwise. */
    private fun syncVerificationWork(journey: OngoingJourney?) {
        val phase = journey?.phase
        if (phase is OngoingJourneyPhase.Verifying) {
            phase.verificationRequests(clock.nowMillis()).forEach(platform::enqueueVerification)
        } else {
            platform.cancelVerification()
        }
    }
}
