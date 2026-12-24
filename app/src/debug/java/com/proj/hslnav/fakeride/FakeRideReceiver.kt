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
        when (intent.action) {
            "START" -> start(intent)
            "GET_OFF" -> controller.getOff()
            "STOP" -> controller.stop()
            else -> Log.w(TAG, "Unknown action ${intent.action}. Use START, GET_OFF or STOP.")
        }
    }

    private fun start(intent: Intent) {
        try {
            controller.start(
                FakeRideRequest.parse(
                    vehicle = intent.getStringExtra("vehicle"),
                    mode = intent.getStringExtra("mode"),
                    route = intent.getStringExtra("route"),
                    near = intent.getStringExtra("near"),
                ),
            )
        } catch (invalid: IllegalArgumentException) {
            Log.w(TAG, "${invalid.message}")
        }
    }

    private companion object {
        const val TAG = "FakeRide"
    }
}
