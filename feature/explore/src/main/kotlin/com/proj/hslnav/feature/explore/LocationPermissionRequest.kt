package com.proj.hslnav.feature.explore

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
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
import androidx.compose.ui.platform.LocalContext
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
    val activity = LocalActivity.current
    val context = LocalContext.current
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    var openSettingsIfDenied by rememberSaveable { mutableStateOf(false) }

    // True after a single denial while Android still allows re-prompting.
    fun wasDeniedOnce(): Boolean = activity?.let { host ->
        host.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION) ||
            host.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
    } ?: false

    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { grants ->
        onResult()
        // The result is empty when the request was cancelled.
        val denied = grants.isNotEmpty() && grants.values.none { it }
        if (denied && openSettingsIfDenied && !wasDeniedOnce()) {
            context.openAppSettings()
        }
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
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).apply {
        if (this@openAppSettings !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Minimal Android environments may omit the app details settings activity.
    }
}

private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)
