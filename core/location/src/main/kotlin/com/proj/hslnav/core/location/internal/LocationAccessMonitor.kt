package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

internal enum class LocationPermission {
    NONE,
    APPROXIMATE,
    PRECISE,
}

internal data class LocationAccess(
    val permission: LocationPermission,
    val isProviderEnabled: Boolean,
)

internal interface LocationAccessMonitor {
    /** Signals once provider changes are being observed, then again after every change. */
    val providerChanges: Flow<Unit>

    fun currentAccess(): LocationAccess
}

internal class AndroidLocationAccessMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationAccessMonitor {
    override val providerChanges: Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(LocationManager.MODE_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()

    override fun currentAccess(): LocationAccess = LocationAccess(
        permission = when {
            isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> LocationPermission.PRECISE
            isGranted(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationPermission.APPROXIMATE
            else -> LocationPermission.NONE
        },
        isProviderEnabled = context.getSystemService<LocationManager>()?.isLocationEnabled == true,
    )

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
