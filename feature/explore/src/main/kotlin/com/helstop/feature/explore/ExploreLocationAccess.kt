package com.helstop.feature.explore

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.helstop.core.location.LocationState

/**
 * Handles every [ExploreEvent.LocationRequest] with the system dialogs and the Settings app.
 *
 * It also asks for location access once by itself when Explore opens, unless the player has already denied it.
 * Starting a journey needs precise location. After that it asks for notifications once on Android 13+, but
 * [onReadyToStart] is called whatever the player answers.
 *
 * @param onAccessChange location access may have changed, called after every answer.
 * @param onRequirePreciseLocation the player tried to start a journey, but did not allow precise location.
 */
@Composable
internal fun rememberExploreLocationAccess(
    locationState: LocationState,
    onAccessChange: () -> Unit,
    onReadyToStart: () -> Unit,
    onRequirePreciseLocation: () -> Unit,
): (ExploreEvent.LocationRequest) -> Unit {
    val context = LocalContext.current
    val currentOnReadyToStart by rememberUpdatedState(onReadyToStart)
    var hasAskedNotifications by rememberSaveable { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        currentOnReadyToStart()
    }

    fun startAfterOptionalNotifications() {
        if (!hasAskedNotifications && context.needsNotificationPermission()) {
            hasAskedNotifications = true
            notificationLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            currentOnReadyToStart()
        }
    }

    val browse = rememberLocationPrompt(AnyLocation) { onAccessChange() }
    val start = rememberLocationPrompt(PreciseLocation) { answer ->
        onAccessChange()
        when (answer) {
            LocationAnswer.ALLOWED -> startAfterOptionalNotifications()
            // Also before Settings opens, so that the player finds the reason when they come back.
            LocationAnswer.DENIED, LocationAnswer.SENT_TO_SETTINGS -> onRequirePreciseLocation()
            LocationAnswer.CANCELLED -> Unit
        }
    }

    LaunchedEffect(locationState) {
        if (locationState == LocationState.PermissionRequired) browse.askFirstTime()
    }

    return remember(context, notificationLauncher, browse, start) {
        { request ->
            when (request) {
                ExploreEvent.AllowLocation -> browse.ask()

                ExploreEvent.StartJourney ->
                    if (context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                        startAfterOptionalNotifications()
                    } else {
                        start.ask()
                    }

                ExploreEvent.TurnOnLocation -> context.openLocationSettings()
            }
        }
    }
}

/** What the player can do on any tab when an **Ongoing Journey** cannot see where they are. */
class JourneyLocationAccess internal constructor(
    /** Shows the system dialog, or opens the app settings when Android no longer shows the dialog. */
    val allowPrecise: () -> Unit,
    val turnOn: () -> Unit,
)

/** @param onAccessChange location access may have changed, called after every answer. */
@Composable
fun rememberJourneyLocationAccess(onAccessChange: () -> Unit): JourneyLocationAccess {
    val context = LocalContext.current
    val upgrade = rememberLocationPrompt(PreciseLocation) { onAccessChange() }
    return remember(context, upgrade) {
        JourneyLocationAccess(allowPrecise = upgrade.ask, turnOn = { context.openLocationSettings() })
    }
}

private enum class LocationAnswer { ALLOWED, DENIED, SENT_TO_SETTINGS, CANCELLED }

private class LocationPrompt(
    /** Shows the system dialog, or opens the app settings when Android no longer shows the dialog. */
    val ask: () -> Unit,
    /** Shows the system dialog, unless this prompt already has or the player denied it on an earlier visit. */
    val askFirstTime: () -> Unit,
)

/**
 * One reason to ask for location, which any one of [sufficientPermissions] satisfies. Each prompt remembers whether it
 * has asked, because only a repeated ask may send the player to Settings.
 */
@Composable
private fun rememberLocationPrompt(
    sufficientPermissions: List<String>,
    onAnswer: (LocationAnswer) -> Unit,
): LocationPrompt {
    val activity = LocalActivity.current
    val context = LocalContext.current
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    var openSettingsIfDenied by rememberSaveable { mutableStateOf(false) }

    // True after a single denial while Android still allows asking again.
    fun wasDeniedOnce(): Boolean =
        activity != null && sufficientPermissions.any(activity::shouldShowRequestPermissionRationale)

    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { grants ->
        val answer = when {
            sufficientPermissions.any { grants[it] == true || context.isGranted(it) } -> LocationAnswer.ALLOWED
            // The result is empty when the request was cancelled.
            grants.isEmpty() -> LocationAnswer.CANCELLED
            openSettingsIfDenied && !wasDeniedOnce() -> LocationAnswer.SENT_TO_SETTINGS
            else -> LocationAnswer.DENIED
        }
        onAnswer(answer)
        if (answer == LocationAnswer.SENT_TO_SETTINGS) context.openAppSettings()
    }

    return remember(activity, launcher, sufficientPermissions) {
        val ask = {
            openSettingsIfDenied = hasAsked && !wasDeniedOnce()
            hasAsked = true
            launcher.launch(LocationPermissions)
        }
        LocationPrompt(
            ask = ask,
            askFirstTime = { if (!hasAsked && !wasDeniedOnce()) ask() },
        )
    }
}

private fun Context.isGranted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.needsNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isGranted(Manifest.permission.POST_NOTIFICATIONS)

private fun Context.openLocationSettings() = openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

private fun Context.openAppSettings() = openSettings(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)

private fun Context.openSettings(intent: Intent) {
    if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Minimal Android environments may omit this settings screen.
    }
}

private val PreciseLocation = listOf(Manifest.permission.ACCESS_FINE_LOCATION)

private val AnyLocation = PreciseLocation + Manifest.permission.ACCESS_COARSE_LOCATION

/** Android only offers precise location when approximate location is requested with it. */
private val LocationPermissions = AnyLocation.toTypedArray()
