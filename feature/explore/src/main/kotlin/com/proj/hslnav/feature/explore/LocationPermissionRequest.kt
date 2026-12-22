package com.proj.hslnav.feature.explore

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.proj.hslnav.core.location.LocationState

/**
 * Asks for location access once when Explore opens, unless the player has already denied it.
 * The returned function asks again, or opens the app settings when Android no longer shows the dialog.
 */
@Composable
internal fun rememberLocationPermissionRequest(
    locationState: LocationState,
    onResult: () -> Unit,
): () -> Unit {
    val activity = checkNotNull(LocalActivity.current)
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    var openSettingsIfDenied by rememberSaveable { mutableStateOf(false) }

    // True only after the first denial. After a second one Android denies without showing the dialog.
    fun wasDeniedOnce() = activity.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)

    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { grants ->
        onResult()
        // The result is empty when the request was cancelled.
        val denied = grants.isNotEmpty() && grants.values.none { it }
        if (denied && openSettingsIfDenied && !wasDeniedOnce()) activity.openAppSettings()
    }

    LaunchedEffect(locationState) {
        if (locationState == LocationState.PermissionRequired && !hasAsked && !wasDeniedOnce()) {
            hasAsked = true
            launcher.launch(LocationPermissions)
        }
    }
    return {
        hasAsked = true
        openSettingsIfDenied = !wasDeniedOnce()
        launcher.launch(LocationPermissions)
    }
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
    )
}

private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)
