package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import java.util.Locale

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/**
 * Shared plain-language status for an **Ongoing Journey**, used by both Explore and notifications
 * so the two never drift out of sync.
 */
data class OngoingJourneyStatusCopy(
    val title: String,
    val subtitle: String? = null,
)

fun OngoingJourney.statusCopy(): OngoingJourneyStatusCopy = when (phase) {
    OngoingJourneyPhase.TRACKING -> trackingStatusCopy()
    OngoingJourneyPhase.VERIFYING -> {
        val waitingForInternet = isOffline || rides.any { it.status == RideStatus.PENDING }
        if (waitingForInternet) {
            OngoingJourneyStatusCopy(
                title = "Waiting to verify your journey",
                subtitle = "Waiting for internet to check offline parts. Held for up to 24 hours.",
            )
        } else {
            OngoingJourneyStatusCopy(
                title = "Checking your rides…",
                subtitle = "Verifying the stops from your journey.",
            )
        }
    }
    OngoingJourneyPhase.ASKING -> OngoingJourneyStatusCopy(
        title = questions.firstOrNull()?.promptTitle() ?: "Confirm your ride",
        subtitle = "Answer once so the right stops count before your reveal.",
    )
    OngoingJourneyPhase.ENDED -> if (acceptedJourneyId != null) {
        OngoingJourneyStatusCopy(
            title = "Journey ready to reveal",
            subtitle = "Tap to see your discovered stops and rewards.",
        )
    } else {
        OngoingJourneyStatusCopy(
            title = "No rides verified",
            subtitle = "No journey was saved to your history.",
        )
    }
}

private fun OngoingJourney.trackingStatusCopy(): OngoingJourneyStatusCopy = when (location) {
    PlayerLocationStatus.PERMISSION_REQUIRED -> OngoingJourneyStatusCopy(
        title = "Location permission needed",
        subtitle = "Allow precise location so HSLNav can match your ride.",
    )
    PlayerLocationStatus.APPROXIMATE_ONLY -> OngoingJourneyStatusCopy(
        title = "Precise location needed",
        subtitle = "Approximate location is too coarse to match a vehicle.",
    )
    PlayerLocationStatus.TURNED_OFF -> OngoingJourneyStatusCopy(
        title = "Location is turned off",
        subtitle = "Turn on device location to match your ride.",
    )
    PlayerLocationStatus.LOCATING, PlayerLocationStatus.AVAILABLE -> activeTrackingStatusCopy()
}

private val OngoingJourney.currentRide: MatchedRide? get() = rides.lastOrNull { it.status == RideStatus.ONGOING }

/** The **Transport Mode** the player is on. After "Not sure" the vehicles can still share it. */
val OngoingJourney.currentMode: TransitMode? get() = currentVehicle?.mode ?: currentRide?.sharedRide()?.mode

private fun OngoingJourney.activeTrackingStatusCopy(): OngoingJourneyStatusCopy {
    val vehicle = currentVehicle
    val stopCount = passedStops().size
    val completedRides = rides.count { it.status != RideStatus.ONGOING }
    return when {
        vehicle != null || currentRide != null -> OngoingJourneyStatusCopy(
            title = vehicle?.statusLabel() ?: "On your ride",
            subtitle = when {
                isOffline -> "No internet · Recording offline"
                stopCount == 0 -> null
                stopCount == 1 -> "1 stop passed"
                else -> "$stopCount stops passed"
            },
        )
        isOffline -> OngoingJourneyStatusCopy(
            title = "No internet · Looking for your ride",
            subtitle = "Offline parts will be checked once you are back online.",
        )
        location == PlayerLocationStatus.LOCATING -> OngoingJourneyStatusCopy(
            title = "Finding your location…",
            subtitle = "Waiting for a precise GPS fix.",
        )
        completedRides > 0 -> {
            val rideText = if (completedRides == 1) "1 ride" else "$completedRides rides"
            val stopText = if (stopCount == 1) "1 stop" else "$stopCount stops"
            OngoingJourneyStatusCopy(
                title = "Looking for your next ride",
                subtitle = "$rideText · $stopText passed",
            )
        }
        else -> OngoingJourneyStatusCopy(
            title = "Looking for your ride",
            subtitle = "Board any HSL vehicle. Stops light up as you ride.",
        )
    }
}

/**
 * Distinct stops passed so far in this **Ongoing Journey**. An **Undecided Ride** adds only
 * the **Transit Locations** that every possible vehicle served, so that none lights up too early.
 */
fun OngoingJourney.passedStops(): List<VehicleTripStop> {
    val seenIds = hashSetOf<String>()
    val result = mutableListOf<VehicleTripStop>()
    rides.forEach { ride ->
        ride.sharedRide()?.stops.orEmpty().forEach { rideStop ->
            val stop = rideStop.stop
            if (seenIds.add(stop.transitLocationId)) {
                result += stop
            }
        }
    }
    return result
}

fun VehicleQuestion.promptTitle(): String {
    val labels = options.map { formatVehicleLabel(it.vehicle?.mode, it.vehicle?.routeName) }.distinct()
    return when (labels.size) {
        0 -> "Which vehicle were you on?"
        1 -> "Were you on ${labels.first().replaceFirstChar { it.lowercase(Locale.ROOT) }}?"
        2 -> "${labels[0]} or ${labels[1].replaceFirstChar { it.lowercase(Locale.ROOT) }}?"
        else -> "Which vehicle were you on?"
    }
}

/** Readable choice label for a [VehicleQuestion] button; adds destination when route names match. */
fun Ride.optionLabel(allOptions: List<Ride>): String {
    val base = formatVehicleLabel(vehicle?.mode, vehicle?.routeName)
    val hasDuplicateLabel = allOptions.count { formatVehicleLabel(it.vehicle?.mode, it.vehicle?.routeName) == base } > 1
    return if (hasDuplicateLabel) "$base · to ${exitStop.stop.location.name}" else base
}

fun RejectedRide.explanationText(): String {
    val reasonText = when (reason) {
        RideRejectionReason.NO_MATCHING_VEHICLE -> "Moved without a matching HSL vehicle"
        RideRejectionReason.NEVER_MATCHED_ONLINE -> "Could not match a vehicle while offline"
        RideRejectionReason.NOT_LEFT_AT_STOP -> "Separated from the vehicle between stops"
        RideRejectionReason.NOT_CLEARLY_ON_BOARD -> "Too slow to confirm you were on board"
        RideRejectionReason.NO_LATER_STOP -> "Did not reach a later stop on the vehicle"
        RideRejectionReason.STILL_ON_BOARD -> "Finished while the vehicle was between stops"
        RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED -> "Offline stretch could not be confirmed"
        RideRejectionReason.TRIP_UNKNOWN -> "HSL timetable did not list this trip's stops"
        RideRejectionReason.FAKE_LOCATION -> "Mock location was ignored"
        RideRejectionReason.NOTHING_SHARED -> "Could not tell which vehicle, and they shared no stops"
    }
    val vehicleLabel = vehicle?.let { formatVehicleLabel(it.mode, it.routeName) }
    return if (vehicleLabel != null) "$vehicleLabel · $reasonText" else reasonText
}

fun formatOngoingElapsed(elapsedMillis: Long): String {
    val totalSeconds = (elapsedMillis.coerceAtLeast(0L)) / 1_000L
    val hours = totalSeconds / SECONDS_PER_HOUR
    val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

private fun LiveVehicle.statusLabel(): String {
    val base = formatVehicleLabel(mode, routeName)
    val tripStops = trip?.stops.orEmpty()
    val nextStopName = nextStopId?.let { id ->
        tripStops.firstOrNull { it.location.id == id || it.parentStation?.id == id }
            ?.let { it.parentStation?.name ?: it.location.name }
    }
    val currentStopName = currentStopId?.let { id ->
        tripStops.firstOrNull { it.location.id == id || it.parentStation?.id == id }
            ?.let { it.parentStation?.name ?: it.location.name }
    }
    return when {
        nextStopName != null -> "$base, next stop $nextStopName"
        currentStopName != null -> "$base, at $currentStopName"
        else -> base
    }
}

private fun formatVehicleLabel(mode: TransitMode?, routeName: String?): String {
    if (mode == null) return "Transit vehicle"
    val modeName = when (mode) {
        TransitMode.METRO -> "Metro"
        TransitMode.TRAM -> "Tram"
        TransitMode.BUS -> "Bus"
        TransitMode.COMMUTER_RAIL -> "Rail"
        TransitMode.FERRY -> "Ferry"
        TransitMode.OTHER -> "Vehicle"
    }
    val trimmed = routeName.orEmpty().trim()
    return if (trimmed.isEmpty()) modeName else "$modeName $trimmed"
}
