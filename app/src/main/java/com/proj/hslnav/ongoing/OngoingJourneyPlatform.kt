package com.proj.hslnav.ongoing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Platform side effects owned by [OngoingJourneyCoordinator]: notifications, WorkManager, and tracking host. */
interface OngoingJourneyPlatform {
    fun hasLocationAccess(): Boolean

    fun startTrackingHost()

    fun syncVerificationWork(journey: OngoingJourney?)

    fun updateOngoingNotification(journey: OngoingJourney)

    fun syncAlerts(journey: OngoingJourney?, isInForeground: Boolean)

    fun clearAlerts()

    fun showPausedNotification()

    fun clearPausedNotification()
}

internal class AndroidOngoingJourneyPlatform @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val notifications: OngoingJourneyNotifications,
    private val verificationWork: JourneyVerificationWork,
) : OngoingJourneyPlatform {
    override fun hasLocationAccess(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    override fun startTrackingHost() = OngoingJourneyService.start(context)

    override fun syncVerificationWork(journey: OngoingJourney?) = verificationWork.sync(journey)

    override fun updateOngoingNotification(journey: OngoingJourney) = notifications.update(journey)

    override fun syncAlerts(journey: OngoingJourney?, isInForeground: Boolean) =
        notifications.syncAlerts(journey, isInForeground)

    override fun clearAlerts() = notifications.clearAlerts()

    override fun showPausedNotification() = notifications.showPaused()

    override fun clearPausedNotification() = notifications.clearPaused()
}
