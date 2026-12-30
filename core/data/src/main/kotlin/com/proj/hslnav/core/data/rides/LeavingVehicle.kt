package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.PlayerFix

/**
 * When the player was last with the vehicle, or null while they still seem to be on board. When no
 * accurate fix was with it, this is [boardedAtMillis].
 *
 * This is deliberately quicker than the exit of a **Ride**: any trusted fix that is not next to the
 * vehicle counts, also one that is too close to it for [Contact.APART]. It is no proof of an exit.
 *
 * @receiver the player's fixes in time order.
 * @param sightings of that one vehicle, in time order and not empty.
 */
internal fun List<PlayerFix>.leftVehicleAtMillis(sightings: List<LiveVehicle>, boardedAtMillis: Long): Long? {
    val track = VehicleTrack(sightings, trip = null)
    val trusted = filter {
        it.atEpochMillis >= boardedAtMillis &&
            it.accuracyMeters <= RideLimits.MAX_TRUSTED_ACCURACY_METERS &&
            track.positionAt(it.atEpochMillis) != null
    }
    val lastTogether = trusted.indexOfLast { track.contactAt(it) == Contact.TOGETHER }
    val hasLeft = trusted.lastIndex - lastTogether >= RideLimits.FIXES_TO_SEPARATE
    return if (hasLeft) trusted.getOrNull(lastTogether)?.atEpochMillis ?: boardedAtMillis else null
}
