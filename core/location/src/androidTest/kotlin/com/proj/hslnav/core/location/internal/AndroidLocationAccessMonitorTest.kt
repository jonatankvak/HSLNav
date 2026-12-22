package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Handler
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidLocationAccessMonitorTest {
    private val context = RecordingContext(InstrumentationRegistry.getInstrumentation().targetContext)
    private val monitor = AndroidLocationAccessMonitor(context)

    @Test
    fun permissionsMapToApproximateAndPreciseAccess() {
        assertEquals(LocationPermission.NONE, monitor.currentAccess().permission)

        context.grantedPermissions = setOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(LocationPermission.APPROXIMATE, monitor.currentAccess().permission)

        context.grantedPermissions += Manifest.permission.ACCESS_FINE_LOCATION
        assertEquals(LocationPermission.PRECISE, monitor.currentAccess().permission)
    }

    @Test
    fun locationModeBroadcastsAreObservedUntilCollectionStops() = runBlocking {
        val changes = Channel<Unit>(Channel.UNLIMITED)
        val collection = launch { monitor.providerChanges.collect(changes::send) }
        withTimeout(TIMEOUT_MILLIS) { changes.receive() }

        assertEquals(listOf(LocationManager.MODE_CHANGED_ACTION), context.observedActions)
        checkNotNull(context.registeredReceiver)
            .onReceive(context, Intent(LocationManager.MODE_CHANGED_ACTION))
        withTimeout(TIMEOUT_MILLIS) { changes.receive() }
        assertNull(context.unregisteredReceiver)

        collection.cancel()
        collection.join()
        assertSame(context.registeredReceiver, context.unregisteredReceiver)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}

private class RecordingContext(base: Context) : ContextWrapper(base) {
    var grantedPermissions = emptySet<String>()
    var observedActions = emptyList<String>()
        private set
    var registeredReceiver: BroadcastReceiver? = null
        private set
    var unregisteredReceiver: BroadcastReceiver? = null
        private set

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission in grantedPermissions) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED

    override fun registerReceiver(
        receiver: BroadcastReceiver?,
        filter: IntentFilter,
        broadcastPermission: String?,
        scheduler: Handler?,
        flags: Int,
    ): Intent? {
        registeredReceiver = receiver
        observedActions = filter.actionsIterator().asSequence().toList()
        return null
    }

    override fun unregisterReceiver(receiver: BroadcastReceiver) {
        unregisteredReceiver = receiver
    }
}
