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

    /** True when precise (`ACCESS_FINE_LOCATION`) access is granted. */
    fun hasPrecisePermission(): Boolean

    fun isLocationEnabled(): Boolean
}

internal class AndroidLocationAccessChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocationAccessChecker {
    override fun hasPermission(): Boolean =
        hasPrecisePermission() || isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    override fun hasPrecisePermission(): Boolean =
        isGranted(Manifest.permission.ACCESS_FINE_LOCATION)

    override fun isLocationEnabled(): Boolean =
        context.getSystemService<LocationManager>()?.isLocationEnabled == true

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
