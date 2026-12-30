package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.isInSamePhaseAs
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import java.util.concurrent.atomic.AtomicBoolean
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
 * notification receiver, and WorkManager worker) so alerts, background verification work, and
 * foreground visibility stay in sync from one place.
 */
@Singleton
class OngoingJourneyCoordinator @Inject constructor(
    private val repository: OngoingJourneyRepository,
    private val platform: OngoingJourneyPlatform,
) {
    private val inForeground = AtomicBoolean(false)

    val currentJourney: OngoingJourney?
        get() = repository.state.value.journeyOrNull

    fun onForegroundStarted() {
        inForeground.set(true)
        platform.clearPausedNotification()
        platform.clearAlerts()
    }

    fun onForegroundStopped(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        inForeground.set(false)
        platform.syncAlerts(currentJourney, isInForeground = false)
    }

    /** Collect only while the app is on screen: Android refuses to start the foreground host otherwise. */
    suspend fun keepRunning() = coroutineScope {
        var verifyJob: Job? = null
        repository.state
            .filterNot { it is OngoingJourneyState.Loading }
            .map { it.journeyOrNull }
            .distinctUntilChanged { old, new -> old.isInSamePhaseAs(new) }
            .collect { journey ->
                platform.clearPausedNotification()
                platform.clearAlerts()
                verifyJob?.cancel()
                verifyJob = null
                platform.syncVerificationWork(journey)
                when (journey?.phase) {
                    is OngoingJourneyPhase.Tracking -> if (platform.hasLocationAccess()) platform.startTrackingHost()
                    is OngoingJourneyPhase.Verifying -> verifyJob = launch {
                        try {
                            repository.verify()
                        } finally {
                            val latest = currentJourney
                            if (latest?.phase !is OngoingJourneyPhase.Verifying) {
                                platform.syncAlerts(latest, inForeground.get())
                                platform.syncVerificationWork(latest)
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
        platform.syncVerificationWork(journey)
        if (journey?.phase is OngoingJourneyPhase.Tracking && isLatestStart()) {
            platform.showPausedNotification()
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
                    repository.state.mapNotNull { it.journeyOrNull }.collect { journey ->
                        platform.updateOngoingNotification(journey)
                        platform.syncAlerts(journey, inForeground.get())
                    }
                }
                launch {
                    // In case Android closes the app before the journey is verified here.
                    val finished = repository.state
                        .mapNotNull { it.journeyOrNull }
                        .first { it.phase is OngoingJourneyPhase.Verifying }
                    platform.syncVerificationWork(finished)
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
            platform.syncAlerts(journey, inForeground.get())
            // Cancel sibling WorkManager requests once verification leaves Verifying; while still
            // Verifying, let WorkManager keep its retry backoff without replacing LAST_ATTEMPT.
            if (journey?.phase !is OngoingJourneyPhase.Verifying) {
                platform.syncVerificationWork(journey)
            }
        }
        return currentJourney?.phase is OngoingJourneyPhase.Verifying
    }

    private fun syncSideEffects() {
        val state = repository.state.value
        if (state is OngoingJourneyState.Loading) return
        val journey = state.journeyOrNull
        platform.syncAlerts(journey, inForeground.get())
        platform.syncVerificationWork(journey)
    }
}
