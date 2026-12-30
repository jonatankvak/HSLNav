package com.proj.hslnav.ongoing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Starts whatever a new or interrupted **Ongoing Journey** needs while the app is on screen. */
class OngoingJourneyResumer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
    private val verificationWork: JourneyVerificationWork,
    private val foregroundState: AppForegroundState,
) {
    fun onForegroundStarted() {
        foregroundState.setInForeground(true)
        notifications.clearPaused()
        notifications.clearAlerts()
    }

    fun onForegroundStopped(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        foregroundState.setInForeground(false)
        notifications.syncAlerts(repository.state.value.journeyOrNull, isInForeground = false)
    }

    /** Collect only while the app is on screen: Android refuses to start the service otherwise. */
    suspend fun keepRunning() = coroutineScope {
        var verifyJob: Job? = null
        repository.state
            .filterNot { it is OngoingJourneyState.Loading }
            .map { it.journeyOrNull }
            .distinctUntilChangedBy { it?.id to it?.phase }
            .collect { journey ->
                notifications.clearPaused()
                notifications.clearAlerts()
                verifyJob?.cancel()
                verifyJob = null
                verificationWork.sync(journey)
                when (journey?.phase) {
                    OngoingJourneyPhase.TRACKING -> if (hasLocationAccess()) OngoingJourneyService.start(context)
                    OngoingJourneyPhase.VERIFYING -> verifyJob = launch { repository.verify() }
                    OngoingJourneyPhase.ASKING, OngoingJourneyPhase.ENDED, null -> Unit
                }
            }
    }

    private fun hasLocationAccess(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
}
