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
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.optionsToShow
import com.proj.hslnav.core.data.ongoing.promptTitle
import com.proj.hslnav.core.data.ongoing.shortOptionLabel
import com.proj.hslnav.core.data.ongoing.statusCopy
import com.proj.hslnav.core.model.LiveVehicleId
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** The notifications of the **Ongoing Journey**. They never contain coordinates. */
@Singleton
class OngoingJourneyNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)
    private var shownOngoing: OngoingSnapshot? = null

    /** The last one is shown. */
    private var openQuestions: List<QuestionKey> = emptyList()
    private var shownRevealKey: String? = null

    init {
        manager.createChannels(context)
    }

    fun create(journey: OngoingJourney?): Notification {
        val status = journey?.statusCopy()
        val title = status?.title ?: context.getString(R.string.ongoing_journey)
        val builder = context.ongoingNotificationBuilder()
            .setContentTitle(title)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        status?.subtitle?.let { builder.setContentText(it) }
        if (journey?.phase == OngoingJourneyPhase.TRACKING) {
            builder.setWhen(journey.startedAtEpochMillis)
                .setUsesChronometer(true)
                .addAction(0, context.getString(R.string.finish_journey), context.finishJourneyIntent())
        }
        return builder.build()
    }

    @Synchronized
    fun update(journey: OngoingJourney) {
        val status = journey.statusCopy()
        val snapshot = OngoingSnapshot(
            title = status.title,
            subtitle = status.subtitle,
            phase = journey.phase,
            startedAtEpochMillis = journey.startedAtEpochMillis,
        )
        if (snapshot == shownOngoing) return
        shownOngoing = snapshot
        show(ONGOING_ID, create(journey))
    }

    /**
     * Posts or clears background question and reveal notifications. Always silent while the app
     * UI is on screen, because Explore shows the banner or opens the reveal directly.
     */
    @Synchronized
    fun syncAlerts(journey: OngoingJourney?, isInForeground: Boolean) {
        if (journey == null || isInForeground) {
            clearAlerts()
            return
        }
        val activeQuestion = journey.activeQuestion
        if (activeQuestion != null) {
            showQuestion(activeQuestion, journey)
        } else {
            openQuestions = emptyList()
            manager.cancel(QUESTION_ID)
        }
        if (journey.phase == OngoingJourneyPhase.ENDED) {
            showEnded(journey)
        } else {
            shownRevealKey = null
            manager.cancel(REVEAL_ID)
        }
    }

    @Synchronized
    fun clearAlerts() {
        openQuestions = emptyList()
        manager.cancel(QUESTION_ID)
        shownRevealKey = null
        manager.cancel(REVEAL_ID)
    }

    /** Tells the player that opening the app continues the **Ongoing Journey**. */
    @Synchronized
    fun showPaused() {
        show(
            PAUSED_ID,
            context.ongoingNotificationBuilder()
                .setContentTitle(context.getString(R.string.journey_paused))
                .setContentText(context.getString(R.string.journey_paused_hint))
                .setAutoCancel(true)
                .build(),
        )
    }

    @Synchronized
    fun clearPaused() = manager.cancel(PAUSED_ID)

    /** Makes a sound for every ride with a question, and once more before the reveal. */
    private fun showQuestion(question: VehicleQuestion, journey: OngoingJourney) {
        val before = openQuestions
        openQuestions =
            journey.questions.map { QuestionKey(it, isLastTime = journey.phase == OngoingJourneyPhase.ASKING) }
        val key = openQuestions.last()
        if (before.lastOrNull() == key) return
        val wasAsked = before.any { it.isLastTime == key.isLastTime && it.findSameRide(openQuestions) == key }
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
            .setSilent(wasAsked)
            // After Android closed the app, only the notification on the screen tells what was asked before.
            .setOnlyAlertOnce(before.isEmpty() && key.isLastTime == isLastTimeOnScreen())
            .addExtras(Bundle().apply { putBoolean(LAST_TIME_EXTRA, key.isLastTime) })
        // Android displays up to three action buttons: two top vehicles plus "Not sure".
        question.optionsToShow(MAX_VEHICLE_ACTIONS).forEach { option ->
            builder.addAction(
                0,
                question.shortOptionLabel(option),
                context.answerQuestionIntent(question.rideStartedAtEpochMillis, question.vehicleIdsOf(option)),
            )
        }
        builder.addAction(
            0,
            context.getString(R.string.vehicle_question_not_sure),
            context.answerQuestionIntent(question.rideStartedAtEpochMillis, vehicleIds = emptyList()),
        )
        show(QUESTION_ID, builder.build())
    }

    private fun isLastTimeOnScreen(): Boolean =
        manager.activeNotifications.any { it.id == QUESTION_ID && it.notification.extras.getBoolean(LAST_TIME_EXTRA) }

    private fun showEnded(journey: OngoingJourney) {
        val key = "${journey.id}:${journey.acceptedJourneyId}"
        if (shownRevealKey == key) return
        shownRevealKey = key
        val status = journey.statusCopy()
        val builder = context.alertNotificationBuilder()
            .setContentTitle(status.title)
            .setAutoCancel(true)
        status.subtitle?.let { builder.setContentText(it) }
        show(REVEAL_ID, builder.build())
    }

    // Without the permission Android drops the notification, which is fine.
    @SuppressLint("MissingPermission")
    private fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    /**
     * @property choices without their order, so that the buttons do not swap while the player reaches for one.
     * @property isLastTime true when the journey waits for the answer.
     */
    private data class QuestionKey(
        val rideStartedAtEpochMillis: Long,
        val choices: Set<Set<LiveVehicleId>>,
        val isLastTime: Boolean,
    ) {
        constructor(question: VehicleQuestion, isLastTime: Boolean) : this(
            rideStartedAtEpochMillis = question.rideStartedAtEpochMillis,
            choices = question.options.map { question.vehicleIdsOf(it).toSet() }.toSet(),
            isLastTime = isLastTime,
        )

        /**
         * Null when the ride no longer has a question. Its start can move when a vehicle is no longer
         * possible, and the next ride can have the same vehicles.
         */
        fun findSameRide(open: List<QuestionKey>): QuestionKey? = open
            .filter { it.choices.flatten().any(choices.flatten()::contains) }
            .minByOrNull { abs(it.rideStartedAtEpochMillis - rideStartedAtEpochMillis) }
    }

    private data class OngoingSnapshot(
        val title: String,
        val subtitle: String?,
        val phase: OngoingJourneyPhase,
        val startedAtEpochMillis: Long,
    )

    companion object {
        const val ONGOING_ID = 1
        const val PAUSED_ID = 2
        const val QUESTION_ID = 3
        const val REVEAL_ID = 4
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
    vehicleIds: List<LiveVehicleId>,
) = PendingIntent.getBroadcast(
    this,
    ANSWER_REQUEST,
    OngoingJourneyActionReceiver.answerIntent(this, rideStartedAtEpochMillis, vehicleIds),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
