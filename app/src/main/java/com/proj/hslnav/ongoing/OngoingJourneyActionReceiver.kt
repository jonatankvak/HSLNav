package com.proj.hslnav.ongoing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.model.LiveVehicleId
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Handles the buttons of the notifications. They need no service, so they work without one running. */
@AndroidEntryPoint
class OngoingJourneyActionReceiver : BroadcastReceiver() {
    @Inject lateinit var actions: OngoingJourneyActions

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FINISH -> handle { actions.finish() }

            ACTION_ANSWER -> if (intent.hasExtra(EXTRA_RIDE_STARTED_AT)) {
                val rideStartedAt = intent.getLongExtra(EXTRA_RIDE_STARTED_AT, 0L)
                val vehicleId = intent.vehicleId()
                handle { actions.answer(rideStartedAt, vehicleId) }
            }
        }
    }

    private fun handle(action: suspend () -> Unit) =
        applicationScope.launchFromReceiver(onReceiverDone = goAsync()::finish, action)

    private fun Intent.vehicleId(): LiveVehicleId? =
        if (hasExtra(EXTRA_OPERATOR_ID) && hasExtra(EXTRA_VEHICLE_NUMBER)) {
            LiveVehicleId(
                operatorId = getIntExtra(EXTRA_OPERATOR_ID, 0),
                vehicleNumber = getIntExtra(EXTRA_VEHICLE_NUMBER, 0),
            )
        } else {
            null
        }

    companion object {
        private const val ACTION_FINISH = "com.proj.hslnav.FINISH_JOURNEY"
        private const val ACTION_ANSWER = "com.proj.hslnav.ANSWER_VEHICLE_QUESTION"
        private const val EXTRA_RIDE_STARTED_AT = "ride_started_at"
        private const val EXTRA_OPERATOR_ID = "operator_id"
        private const val EXTRA_VEHICLE_NUMBER = "vehicle_number"

        fun finishIntent(context: Context): Intent =
            Intent(context, OngoingJourneyActionReceiver::class.java).setAction(ACTION_FINISH)

        /** @param vehicleId null for "Not sure". */
        fun answerIntent(context: Context, rideStartedAtEpochMillis: Long, vehicleId: LiveVehicleId?): Intent =
            Intent(context, OngoingJourneyActionReceiver::class.java)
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
