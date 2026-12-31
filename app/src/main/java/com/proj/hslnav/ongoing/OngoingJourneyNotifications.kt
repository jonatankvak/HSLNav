package com.proj.hslnav.ongoing

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.proj.hslnav.MainActivity
import com.proj.hslnav.R
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.optionsToShow
import com.proj.hslnav.core.data.ongoing.promptTitle
import com.proj.hslnav.core.data.ongoing.shortOptionLabel
import com.proj.hslnav.core.data.ongoing.statusCopy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The notifications that can be on the screen besides the one of the tracking host. */
enum class OngoingJourneyAlert(val notificationId: Int) {
    PAUSED(2),
    QUESTION(3),
    REVEAL(4),
}

/**
 * Builds and posts the notifications of the **Ongoing Journey**. They never contain coordinates.
 * [OngoingJourneyCoordinator] decides when they change.
 */
class OngoingJourneyNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createChannels(context)
    }

    /** @param journey null while the journey is still being loaded. */
    fun createOngoing(journey: OngoingJourney?): Notification {
        val status = journey?.statusCopy()
        val title = status?.title ?: context.getString(R.string.ongoing_journey)
        val builder = context.ongoingNotificationBuilder()
            .setContentTitle(title)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        status?.subtitle?.let { builder.setContentText(it) }
        if (journey?.phase is OngoingJourneyPhase.Tracking) {
            builder.setWhen(journey.startedAtEpochMillis)
                .setUsesChronometer(true)
                .addAction(0, context.getString(R.string.finish_journey), context.finishJourneyIntent())
        }
        return builder.build()
    }

    fun showOngoing(journey: OngoingJourney) = show(ONGOING_ID, createOngoing(journey))

    fun showQuestion(alert: QuestionAlert) = show(OngoingJourneyAlert.QUESTION.notificationId, createQuestion(alert))

    /** Whether the question on the screen is one with [QuestionAlert.isLastTime]. */
    fun isLastTimeQuestionOnScreen(): Boolean = manager.activeNotifications.any {
        it.id == OngoingJourneyAlert.QUESTION.notificationId && it.notification.extras.getBoolean(LAST_TIME_EXTRA)
    }

    fun showReveal(journey: OngoingJourney) = show(OngoingJourneyAlert.REVEAL.notificationId, createReveal(journey))

    fun showPaused() {
        show(
            OngoingJourneyAlert.PAUSED.notificationId,
            context.ongoingNotificationBuilder()
                .setContentTitle(context.getString(R.string.journey_paused))
                .setContentText(context.getString(R.string.journey_paused_hint))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun clear(alert: OngoingJourneyAlert) = manager.cancel(alert.notificationId)

    private fun createQuestion(alert: QuestionAlert): Notification {
        val question = alert.question
        val hasRoomForAll = question.options.size <= MAX_VEHICLE_ACTIONS
        val builder = context.alertNotificationBuilder()
            .setContentTitle(question.promptTitle())
            .setContentText(
                if (hasRoomForAll) {
                    context.getString(R.string.vehicle_question_hint)
                } else {
                    context.getString(R.string.vehicle_question_more_choices, question.options.size)
                },
            )
            .setAutoCancel(true)
            .setSilent(alert.isSilent)
            .setOnlyAlertOnce(alert.onlyAlertOnce)
            .addExtras(Bundle().apply { putBoolean(LAST_TIME_EXTRA, alert.isLastTime) })
        // Android displays up to three action buttons: two top vehicles plus "Not sure".
        question.optionsToShow(MAX_VEHICLE_ACTIONS).forEach { option ->
            builder.addAction(
                0,
                question.shortOptionLabel(option),
                context.answerQuestionIntent(question.rideStartedAtEpochMillis, question.choiceOf(option)),
            )
        }
        builder.addAction(
            0,
            context.getString(R.string.vehicle_question_not_sure),
            context.answerQuestionIntent(question.rideStartedAtEpochMillis, VehicleChoice.NotSure),
        )
        return builder.build()
    }

    private fun createReveal(journey: OngoingJourney): Notification {
        val status = journey.statusCopy()
        val builder = context.alertNotificationBuilder()
            .setContentTitle(status.title)
            .setAutoCancel(true)
        status.subtitle?.let { builder.setContentText(it) }
        return builder.build()
    }

    // Without the permission Android drops the notification, which is fine.
    @SuppressLint("MissingPermission")
    private fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    companion object {
        const val ONGOING_ID = 1
    }
}

private const val CHANNEL_ID = "ongoing_journey"
private const val ALERT_CHANNEL_ID = "ongoing_journey_alerts"
private const val MAX_VEHICLE_ACTIONS = 2
private const val LAST_TIME_EXTRA = "com.proj.hslnav.LAST_TIME"
private const val OPEN_APP_REQUEST = 0
private const val FINISH_REQUEST = 1
private const val OPEN_RESULT_REQUEST = 2
private const val ANSWER_REQUEST = 3

private fun NotificationManagerCompat.createChannels(context: Context) {
    createNotificationChannel(
        NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.ongoing_journey))
            .build(),
    )
    createNotificationChannel(
        NotificationChannelCompat.Builder(ALERT_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(context.getString(R.string.journey_alerts_channel))
            .build(),
    )
}

private fun Context.ongoingNotificationBuilder() = NotificationCompat.Builder(this, CHANNEL_ID)
    .setSmallIcon(R.drawable.ic_notification)
    .setContentIntent(openAppIntent())
    .setSilent(true)

private fun Context.alertNotificationBuilder() = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
    .setSmallIcon(R.drawable.ic_notification)
    .setContentIntent(openOngoingResultIntent())

private fun Context.openAppIntent() = PendingIntent.getActivity(
    this,
    OPEN_APP_REQUEST,
    Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_IMMUTABLE,
)

private fun Context.openOngoingResultIntent() = PendingIntent.getActivity(
    this,
    OPEN_RESULT_REQUEST,
    Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(MainActivity.EXTRA_OPEN_ONGOING_RESULT, true),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

private fun Context.finishJourneyIntent() = PendingIntent.getBroadcast(
    this,
    FINISH_REQUEST,
    OngoingJourneyActionReceiver.finishIntent(this),
    PendingIntent.FLAG_IMMUTABLE,
)

private fun Context.answerQuestionIntent(
    rideStartedAtEpochMillis: Long,
    choice: VehicleChoice,
) = PendingIntent.getBroadcast(
    this,
    ANSWER_REQUEST,
    OngoingJourneyActionReceiver.answerIntent(this, rideStartedAtEpochMillis, choice),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
