package com.proj.hslnav.ongoing

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.proj.hslnav.MainActivity
import com.proj.hslnav.R
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The notifications of the **Ongoing Journey**. They never contain coordinates. */
class OngoingJourneyNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)
    private var shown: Pair<Int, Long?>? = null

    fun create(journey: OngoingJourney?): Notification {
        createChannel()
        val builder = builder()
            .setContentTitle(context.getString(journey.titleId()))
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (journey?.phase == OngoingJourneyPhase.TRACKING) {
            builder.setWhen(journey.startedAtEpochMillis)
                .setUsesChronometer(true)
                .addAction(0, context.getString(R.string.finish_journey), finishIntent())
        }
        return builder.build()
    }

    fun update(journey: OngoingJourney) {
        val content = journey.titleId() to journey.startedAtEpochMillis
        if (content == shown) return
        shown = content
        show(ONGOING_ID, create(journey))
    }

    /** Tells the player that opening the app continues the **Ongoing Journey**. */
    fun showPaused() {
        createChannel()
        show(
            PAUSED_ID,
            builder()
                .setContentTitle(context.getString(R.string.journey_paused))
                .setContentText(context.getString(R.string.journey_paused_hint))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun clearPaused() = manager.cancel(PAUSED_ID)

    // Without the permission Android drops the notification, which is fine.
    @SuppressLint("MissingPermission")
    private fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    private fun builder() = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentIntent(openAppIntent())
        .setSilent(true)

    private fun createChannel() = manager.createNotificationChannel(
        NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.ongoing_journey))
            .build(),
    )

    private fun openAppIntent() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun finishIntent() = PendingIntent.getService(
        context,
        0,
        Intent(context, OngoingJourneyService::class.java).setAction(OngoingJourneyService.ACTION_FINISH),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ONGOING_ID = 1
        const val PAUSED_ID = 2
        private const val CHANNEL_ID = "ongoing_journey"
    }
}

private fun OngoingJourney?.titleId(): Int =
    if (this == null || phase == OngoingJourneyPhase.TRACKING) R.string.ongoing_journey else R.string.checking_rides
