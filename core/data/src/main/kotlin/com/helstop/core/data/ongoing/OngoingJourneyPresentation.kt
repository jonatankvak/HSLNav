package com.helstop.core.data.ongoing

import com.helstop.core.model.RejectedRide
import com.helstop.core.model.RideRejectionReason
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop
import java.util.Locale

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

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

/** One **Ride** that did not count, for a row in the Reward Panel (`DESIGN.md` §7.3). */
data class DroppedRideNotice(
    val title: String,
    val reason: String,
)

/** Each **Ride** that did not count, deduplicated by what the player reads. */
fun List<RejectedRide>.toDroppedRideNotices(): List<DroppedRideNotice> = map { ride ->
    val title = ride.vehicle
        ?.let { "${formatVehicleLabel(it.mode, it.routeName)} didn't count" }
        ?: "One ride didn't count"
    DroppedRideNotice(title = title, reason = ride.reasonText())
}.distinct()

internal const val NO_VEHICLE_MOVED_ALONG = "No HSL vehicle moved along with you."

/** See the table in `DESIGN.md` §7.3. */
internal fun RejectedRide.reasonText(): String {
    val vehicleNoun = vehicle?.mode?.vehicleNoun ?: "vehicle"
    return when (reason) {
        RideRejectionReason.NO_MATCHING_VEHICLE -> NO_VEHICLE_MOVED_ALONG
        RideRejectionReason.NEVER_MATCHED_ONLINE -> "You were offline, so we couldn't tell which vehicle it was."
        RideRejectionReason.NOT_LEFT_AT_STOP -> "We lost the $vehicleNoun between two stops."
        RideRejectionReason.NOT_CLEARLY_ON_BOARD -> "It was too slow to tell if you were on board."
        RideRejectionReason.NO_LATER_STOP -> "You didn't reach another stop with it."
        RideRejectionReason.STILL_ON_BOARD -> "You finished while the $vehicleNoun was between stops."
        RideRejectionReason.UNSEEN_PART_NOT_CONFIRMED -> "We couldn't check the part you rode offline."
        RideRejectionReason.TRIP_UNKNOWN -> "HSL's timetable doesn't list its stops."
        RideRejectionReason.FAKE_LOCATION -> "Your phone was using a mock location."
        RideRejectionReason.NOTHING_SHARED -> "We couldn't tell which vehicle it was."
    }
}

/** One vehicle in the middle of a sentence, or null when the **Transport Mode** has no short word for it. */
internal val TransitMode.vehicleNoun: String?
    get() = when (this) {
        TransitMode.METRO -> "metro"
        TransitMode.TRAM -> "tram"
        TransitMode.BUS -> "bus"
        TransitMode.FERRY -> "ferry"
        TransitMode.COMMUTER_RAIL, TransitMode.OTHER -> null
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

internal fun formatVehicleLabel(mode: TransitMode?, routeName: String?): String {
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
