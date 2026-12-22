package com.proj.hslnav.core.location.internal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal interface LocationAccessChecker {
    /** Approximate access is enough. */
    fun hasPermission(): Boolean

    fun isLocationEnabled(): Boolean
}

internal class AndroidLocationAccessChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationAccessChecker {
    override fun hasPermission(): Boolean =
        isGranted(Manifest.permission.ACCESS_COARSE_LOCATION) || isGranted(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun isLocationEnabled(): Boolean =
        context.getSystemService<LocationManager>()?.isLocationEnabled == true

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
