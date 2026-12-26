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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Starts whatever a new or interrupted **Ongoing Journey** needs while the app is on screen. */
class OngoingJourneyResumer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tracker: OngoingJourneyTracker,
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
) {
    /** Collect only while the app is on screen: Android refuses to start the service otherwise. */
    suspend fun keepRunning() {
        tracker.load()
        repository.state.map { it.journeyOrNull?.phase }.distinctUntilChanged().collect { phase ->
            notifications.clearPaused()
            when (phase) {
                OngoingJourneyPhase.TRACKING -> if (hasLocationAccess()) OngoingJourneyService.start(context)
                OngoingJourneyPhase.VERIFYING -> VerifyOngoingJourneyJob.schedule(context)
                OngoingJourneyPhase.ASKING, OngoingJourneyPhase.ENDED, null -> Unit
            }
        }
    }

    private fun hasLocationAccess(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
}
