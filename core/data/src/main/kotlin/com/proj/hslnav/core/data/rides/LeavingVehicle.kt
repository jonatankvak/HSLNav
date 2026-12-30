package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RideStatus

/**
 * The vehicles of the rides that go on. Any option can turn out to be the right one, so each has an entry.
 *
 * @param fixes the player's real ones, in time order.
 */
internal fun List<MatchedRide>.ongoingVehicles(
    tracks: List<VehicleTrack>,
    fixes: List<PlayerFix>,
): Map<LiveVehicleId, OngoingVehicle> {
    val tracksById = tracks.groupBy { it.vehicle.id }
    return filter { it.status == RideStatus.ONGOING }
        .flatMap(MatchedRide::options)
        .mapNotNull { option ->
            option.vehicle?.id?.let { id ->
                val ownTracks = tracksById.getValue(id)
                id to OngoingVehicle(
                    lastSeenAtEpochMillis = ownTracks.maxOf { it.points.last().atMillis },
                    leftAtEpochMillis = ownTracks.leftAtMillis(fixes, option.boardingStop.visitedAtEpochMillis),
                )
            }
        }
        .toMap()
}

/**
 * When the player was last with the vehicle, or null while they still seem to be on board. When no
 * accurate fix was with it, this is [boardedAtMillis].
 *
 * This is deliberately quicker than the exit of a **Ride**: any trusted fix that is not next to the
 * vehicle counts, also one that is too close to it for [Contact.APART].
 *
 * @receiver the tracks of one vehicle, which can start its next **Vehicle Trip** with the player on board.
 */
private fun List<VehicleTrack>.leftAtMillis(fixes: List<PlayerFix>, boardedAtMillis: Long): Long? {
    val trusted = fixes.filter { fix ->
        fix.atEpochMillis >= boardedAtMillis &&
            fix.accuracyMeters <= RideLimits.MAX_TRUSTED_ACCURACY_METERS &&
            any { it.positionAt(fix.atEpochMillis) != null }
    }
    val lastTogether = trusted.indexOfLast { fix -> any { it.contactAt(fix) == Contact.TOGETHER } }
    val hasLeft = trusted.lastIndex - lastTogether >= RideLimits.FIXES_TO_SEPARATE
    return if (hasLeft) trusted.getOrNull(lastTogether)?.atEpochMillis ?: boardedAtMillis else null
}
