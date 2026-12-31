package com.proj.hslnav.ongoing

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Keeps the **Ongoing Journey** going with the screen locked or another app open. Location access
 * "while using the app" is enough, because it starts while the app is on screen.
 */
@AndroidEntryPoint
class OngoingJourneyService : LifecycleService() {
    @Inject lateinit var coordinator: OngoingJourneyCoordinator

    @Inject lateinit var notifications: OngoingJourneyNotifications

    private var tracking: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId: Int = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        if (!showInForeground()) {
            // Android restarted the app in the background, where it may not use the location.
            lifecycleScope.launch { stopPaused(startId) }
            return START_NOT_STICKY
        }
        if (tracking?.isActive != true) tracking = lifecycleScope.launch { track(startId) }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private suspend fun stopPaused(startId: Int) {
        coordinator.onServiceForegroundDenied(isLatestStart = { startId == lastStartId })
        stopSelf(startId)
    }

    private suspend fun track(handledStartId: Int) {
        val journey = try {
            holdWakeLock()
            coordinator.runTracking()
        } finally {
            releaseWakeLock()
            tracking = null
        }
        if (lastStartId != handledStartId && journey?.phase is OngoingJourneyPhase.Tracking) {
            tracking = lifecycleScope.launch { track(lastStartId) }
        } else {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
        }
    }

    private fun showInForeground(): Boolean = try {
        coordinator.showInitialNotification { journey ->
            ServiceCompat.startForeground(
                this,
                OngoingJourneyNotifications.ONGOING_ID,
                notifications.createOngoing(journey),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        }
        true
    } catch (_: SecurityException) {
        false
    } catch (failure: IllegalStateException) {
        if (!failure.isStartNotAllowed()) throw failure
        false
    }

    /** Without it the phone sleeps between two locations, and the vehicle feed disconnects. */
    private fun holdWakeLock() {
        releaseWakeLock()
        wakeLock = getSystemService<PowerManager>()
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HSLNav:OngoingJourney")
            ?.apply { acquire(MAX_WAKE_LOCK_MILLIS) }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    companion object {
        private const val MAX_WAKE_LOCK_MILLIS = 12 * 60 * 60_000L

        /**
         * Call it only while the app is on screen and may use the location.
         *
         * Not startForegroundService(): after that, Android crashes the app if the service cannot go
         * to the foreground, for example because the player just left the app or removed the
         * permission. With startService() the service can stop itself and show that it is paused.
         */
        fun start(context: Context) {
            try {
                context.startService(Intent(context, OngoingJourneyService::class.java))
            } catch (_: IllegalStateException) {
                // The app just left the screen. The service starts when the app is opened again.
            }
        }
    }
}

private fun IllegalStateException.isStartNotAllowed(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && this is ForegroundServiceStartNotAllowedException
