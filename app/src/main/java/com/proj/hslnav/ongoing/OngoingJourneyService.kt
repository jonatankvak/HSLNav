package com.proj.hslnav.ongoing

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the **Ongoing Journey** going with the screen locked or another app open. Location access
 * "while using the app" is enough, because it starts while the app is on screen.
 */
@AndroidEntryPoint
class OngoingJourneyService : Service() {
    @Inject lateinit var tracker: OngoingJourneyTracker

    @Inject lateinit var repository: OngoingJourneyRepository

    @Inject lateinit var notifications: OngoingJourneyNotifications

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tracking: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!showInForeground()) {
            // Android restarted the app in the background, where it may not use the location.
            notifications.showPaused()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_FINISH) scope.launch { repository.finish() }
        if (tracking == null) tracking = scope.launch { track() }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private suspend fun track() {
        holdWakeLock()
        val updates = scope.launch {
            repository.state.map { it.journeyOrNull }.filterNotNull().collect(notifications::update)
        }
        val fallback = scope.launch {
            repository.state.first { it.journeyOrNull?.phase == OngoingJourneyPhase.VERIFYING }
            // Finishes the job if the app is closed now, or if the phone is offline.
            VerifyOngoingJourneyJob.schedule(this@OngoingJourneyService)
        }
        tracker.run()
        updates.cancel()
        fallback.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun showInForeground(): Boolean = try {
        val notification = notifications.create(repository.state.value.journeyOrNull)
        ServiceCompat.startForeground(
            this,
            OngoingJourneyNotifications.ONGOING_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )
        true
    } catch (_: SecurityException) {
        false
    } catch (failure: IllegalStateException) {
        if (!failure.isStartNotAllowed()) throw failure
        false
    }

    /** Without it the phone sleeps between two locations, and the vehicle feed disconnects. */
    private fun holdWakeLock() {
        wakeLock = getSystemService<PowerManager>()
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HSLNav:OngoingJourney")
            ?.apply { acquire(MAX_WAKE_LOCK_MILLIS) }
    }

    companion object {
        internal const val ACTION_FINISH = "com.proj.hslnav.FINISH_JOURNEY"
        private const val MAX_WAKE_LOCK_MILLIS = 12 * 60 * 60_000L

        /** Call it only while the app is on screen and may use the location. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, OngoingJourneyService::class.java))
        }
    }
}

private fun IllegalStateException.isStartNotAllowed(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && this is ForegroundServiceStartNotAllowedException
