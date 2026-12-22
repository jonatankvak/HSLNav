package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal enum class LocationPermission {
    NONE,
    APPROXIMATE,
    PRECISE,
}

internal data class LocationAccess(
    val permission: LocationPermission,
    val isProviderEnabled: Boolean,
)

internal interface LocationAccessChecker {
    fun currentAccess(): LocationAccess
}

internal class AndroidLocationAccessChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationAccessChecker {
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
