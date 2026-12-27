package com.proj.hslnav.ongoing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Starts whatever a new or interrupted **Ongoing Journey** needs while the app is on screen. */
class OngoingJourneyResumer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tracker: OngoingJourneyTracker,
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
    private val foregroundState: AppForegroundState,
) {
    /** Collect only while the app is on screen: Android refuses to start the service otherwise. */
    suspend fun keepRunning() {
        foregroundState.setInForeground(true)
        notifications.clearPaused()
        notifications.clearAlerts()
        try {
            coroutineScope {
                tracker.load()
                var verifyJob: Job? = null
                repository.state
                    .map { state -> state.journeyOrNull?.let { it.phase to it.finishedAtEpochMillis } }
                    .distinctUntilChanged()
                    .collect { state ->
                        notifications.clearPaused()
                        notifications.clearAlerts()
                        verifyJob?.cancel()
                        verifyJob = null
                        when (state?.first) {
                            OngoingJourneyPhase.TRACKING -> if (hasLocationAccess()) {
                                OngoingJourneyService.start(context)
                            }
                            OngoingJourneyPhase.VERIFYING -> {
                                VerifyOngoingJourneyJob.schedule(
                                    context = context,
                                    finishedAtEpochMillis = state.second,
                                    delayMillis = VerifyOngoingJourneyJob.FALLBACK_DELAY_MILLIS,
                                )
                                verifyJob = launch { tracker.verify() }
                            }
                            OngoingJourneyPhase.ASKING, OngoingJourneyPhase.ENDED, null -> {
                                VerifyOngoingJourneyJob.cancel(context)
                            }
                        }
                    }
            }
        } finally {
            foregroundState.setInForeground(false)
            notifications.syncAlerts(repository.state.value.journeyOrNull, isInForeground = false)
        }
    }

    private fun hasLocationAccess(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
}
