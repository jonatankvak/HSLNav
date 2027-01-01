package com.helstop.core.data.rides

import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.OfflinePeriod
import com.helstop.core.model.PlayerFix
import com.helstop.core.model.RejectedRide

/**
 * Everything recorded during an **Ongoing Journey**. The lists can be in any order.
 *
 * @property vehicleSightings each reported position of the **Live Vehicles** around the player, and
 * of the ones [RideMatches.vehiclesToFollow] asked for.
 * @property offlinePeriods before ending one, look for [RideMatches.vehiclesToFollow] once more: their
 * positions show whether a **Pending Ride** is right.
 * @property isFinished true once the player tapped Finish or the **Ongoing Journey** ended by itself.
 */
data class RideLog(
    val fixes: List<PlayerFix>,
    val vehicleSightings: List<LiveVehicle>,
    val offlinePeriods: List<OfflinePeriod>,
    val nowEpochMillis: Long,
    val isFinished: Boolean,
) {
    internal val isOfflineNow: Boolean get() = offlinePeriods.any { it.endedAtEpochMillis == null }
}

/**
 * @property rides in travel order.
 * @property rejected travel that no ride in [rides] covers, in travel order.
 * @property vehiclesToFollow vehicles the player may be on. Their positions are needed even when
 * they are far from the last fix, such as a **Metro** train in a tunnel.
 * @property ongoingVehicles the vehicles of the [rides] that go on.
 * @property lastFastTravelAtEpochMillis when the player last moved as fast as a vehicle, on a **Ride**
 * or not. Null when they never did.
 */
data class RideMatches(
    val rides: List<MatchedRide>,
    val rejected: List<RejectedRide>,
    val vehiclesToFollow: Set<LiveVehicleId>,
    val ongoingVehicles: Map<LiveVehicleId, OngoingVehicle>,
    val lastFastTravelAtEpochMillis: Long?,
)

/**
 * How far the player is known to have come with the vehicle of a **Ride** that goes on.
 *
 * @property lastSeenAtEpochMillis its last position that was compared with the player's. Nothing is
 * known yet about later ones.
 * @property leftAtEpochMillis when the player was last with it, or null while they still seem to be on
 * board. This is known before the exit of the **Ride** is certain, and it is no proof of one.
 * @property isBetweenStops true while the **Ride** would not count if the **Ongoing Journey** ended now, because
 * nobody can get off here.
 */
data class OngoingVehicle(
    val lastSeenAtEpochMillis: Long,
    val leftAtEpochMillis: Long?,
    val isBetweenStops: Boolean,
)

/** False for a location that says too little about where the player is to match **Rides** with it. */
internal fun isUsableForMatching(accuracyMeters: Float): Boolean = accuracyMeters <= RideLimits.MAX_ACCURACY_METERS
