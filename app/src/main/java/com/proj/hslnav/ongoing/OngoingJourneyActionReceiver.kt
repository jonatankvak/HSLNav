package com.proj.hslnav.ongoing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.model.LiveVehicleId
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Handles the buttons of the notifications. They need no service, so they work without one running. */
@AndroidEntryPoint
class OngoingJourneyActionReceiver : BroadcastReceiver() {
    @Inject lateinit var coordinator: OngoingJourneyCoordinator

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FINISH -> handle { coordinator.finishFromNotification() }

            ACTION_ANSWER -> {
                val choice = answeredChoice(intent)
                if (choice != null && intent.hasExtra(EXTRA_RIDE_STARTED_AT)) {
                    val rideStartedAt = intent.getLongExtra(EXTRA_RIDE_STARTED_AT, 0L)
                    handle { coordinator.answerFromNotification(rideStartedAt, choice) }
                }
            }
        }
    }

    private fun handle(action: suspend () -> Unit) =
        applicationScope.launchFromReceiver(onReceiverDone = goAsync()::finish, action)

    companion object {
        private const val ACTION_FINISH = "com.proj.hslnav.FINISH_JOURNEY"
        private const val ACTION_ANSWER = "com.proj.hslnav.ANSWER_VEHICLE_QUESTION"
        private const val EXTRA_RIDE_STARTED_AT = "ride_started_at"
        private const val EXTRA_OPERATOR_IDS = "operator_ids"
        private const val EXTRA_VEHICLE_NUMBERS = "vehicle_numbers"

        fun finishIntent(context: Context): Intent =
            Intent(context, OngoingJourneyActionReceiver::class.java).setAction(ACTION_FINISH)

        /**
         * Every answer has its own identity. Without it, Android would use the vehicles of a new question
         * also for the buttons that are still on the screen from the one before.
         */
        fun answerIntent(context: Context, rideStartedAtEpochMillis: Long, choice: VehicleChoice): Intent =
            Intent(context, OngoingJourneyActionReceiver::class.java)
                .setAction(ACTION_ANSWER)
                .setIdentifier("$rideStartedAtEpochMillis:${choice.vehicleIds}")
                .putExtra(EXTRA_RIDE_STARTED_AT, rideStartedAtEpochMillis)
                .putExtra(EXTRA_OPERATOR_IDS, choice.vehicleIds.map(LiveVehicleId::operatorId).toIntArray())
                .putExtra(EXTRA_VEHICLE_NUMBERS, choice.vehicleIds.map(LiveVehicleId::vehicleNumber).toIntArray())

        /** Null when the intent does not say what was answered. That must not count as "Not sure". */
        internal fun answeredChoice(answerIntent: Intent): VehicleChoice? {
            val operatorIds = answerIntent.getIntArrayExtra(EXTRA_OPERATOR_IDS)
            val vehicleNumbers = answerIntent.getIntArrayExtra(EXTRA_VEHICLE_NUMBERS)
            if (operatorIds == null || vehicleNumbers == null || operatorIds.size != vehicleNumbers.size) return null
            val vehicleIds = operatorIds.zip(vehicleNumbers, ::LiveVehicleId)
            return if (vehicleIds.isEmpty()) VehicleChoice.NotSure else VehicleChoice.Vehicles(vehicleIds)
        }
    }
}

/** Android reports the app as not responding when a receiver takes 10 seconds. */
internal const val MAX_RECEIVER_MILLIS = 8_000L

/**
 * Calls [onReceiverDone] when [action] ends or the receiver runs out of time. In the second case
 * [action] is not cancelled, but Android may close the app before it ends.
 */
internal fun CoroutineScope.launchFromReceiver(onReceiverDone: () -> Unit, action: suspend () -> Unit) {
    val work = launch { action() }
    launch {
        withTimeoutOrNull(MAX_RECEIVER_MILLIS) { work.join() }
        onReceiverDone()
    }
}
