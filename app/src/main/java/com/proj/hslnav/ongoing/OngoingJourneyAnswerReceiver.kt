package com.proj.hslnav.ongoing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import com.proj.hslnav.core.model.LiveVehicleId
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles vehicle-question action taps from background notifications without needing to start a
 * foreground service (which Android restricts from the background after tracking has stopped).
 */
@AndroidEntryPoint
class OngoingJourneyAnswerReceiver : BroadcastReceiver() {
    @Inject lateinit var tracker: OngoingJourneyTracker

    @Inject lateinit var repository: OngoingJourneyRepository

    @Inject lateinit var notifications: OngoingJourneyNotifications

    @Inject lateinit var foregroundState: AppForegroundState

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ANSWER) return
        val startedAt = intent.getLongExtra(EXTRA_RIDE_STARTED_AT, NO_TIMESTAMP)
        if (startedAt == NO_TIMESTAMP) return
        val chosen = if (intent.hasExtra(EXTRA_OPERATOR_ID) && intent.hasExtra(EXTRA_VEHICLE_NUMBER)) {
            LiveVehicleId(
                operatorId = intent.getIntExtra(EXTRA_OPERATOR_ID, 0),
                vehicleNumber = intent.getIntExtra(EXTRA_VEHICLE_NUMBER, 0),
            )
        } else {
            null
        }
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) {
                    tracker.load()
                    var question = repository.state.value.journeyOrNull
                        ?.questions
                        ?.firstOrNull { it.rideStartedAtEpochMillis == startedAt }
                    if (question == null) {
                        // After process death, saved journeys reload without in-memory questions.
                        tracker.refreshLocalQuestions()
                        question = repository.state.value.journeyOrNull
                            ?.questions
                            ?.firstOrNull { it.rideStartedAtEpochMillis == startedAt }
                    }
                    if (question != null) {
                        repository.answer(question, chosen)
                    }
                    notifications.syncAlerts(
                        journey = repository.state.value.journeyOrNull,
                        isInForeground = foregroundState.isInForeground,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.proj.hslnav.ANSWER_VEHICLE_QUESTION"
        const val EXTRA_RIDE_STARTED_AT = "ride_started_at"
        const val EXTRA_OPERATOR_ID = "operator_id"
        const val EXTRA_VEHICLE_NUMBER = "vehicle_number"
        private const val NO_TIMESTAMP = Long.MIN_VALUE
        private const val ANSWER_TIMEOUT_MILLIS = 8_000L

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun intent(
            context: Context,
            rideStartedAtEpochMillis: Long,
            vehicleId: LiveVehicleId?,
        ): Intent = Intent(context, OngoingJourneyAnswerReceiver::class.java)
            .setAction(ACTION_ANSWER)
            .putExtra(EXTRA_RIDE_STARTED_AT, rideStartedAtEpochMillis)
            .apply {
                if (vehicleId != null) {
                    putExtra(EXTRA_OPERATOR_ID, vehicleId.operatorId)
                    putExtra(EXTRA_VEHICLE_NUMBER, vehicleId.vehicleNumber)
                }
            }
    }
}
