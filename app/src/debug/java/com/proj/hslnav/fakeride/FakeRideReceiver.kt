package com.proj.hslnav.fakeride

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The adb entry point of the fake-ride tool. `app/README.md` lists the commands. */
@AndroidEntryPoint
class FakeRideReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: FakeRideController

    override fun onReceive(context: Context, intent: Intent) {
        dispatchFakeRideAction(
            controller = controller,
            action = intent.action,
            extra = intent::getStringExtra,
            warn = { Log.w(TAG, it) },
        )
    }

    private companion object {
        const val TAG = "FakeRide"
    }
}

internal fun dispatchFakeRideAction(
    controller: FakeRideController,
    action: String?,
    extra: (String) -> String? = { null },
    warn: (String) -> Unit = {},
) {
    when (action) {
        "START" -> try {
            controller.start(
                FakeRideRequest.parse(
                    vehicle = extra("vehicle"),
                    mode = extra("mode"),
                    route = extra("route"),
                    near = extra("near"),
                ),
            )
        } catch (invalid: IllegalArgumentException) {
            warn("${invalid.message}")
        }
        "GET_OFF" -> controller.getOff()
        "STOP" -> controller.stop()
        else -> warn("Unknown action $action. Use START, GET_OFF or STOP.")
    }
}
