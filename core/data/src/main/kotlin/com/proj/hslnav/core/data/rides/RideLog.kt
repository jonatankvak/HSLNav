package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide

/** @property isFake true when Android marks the location as coming from a mock provider. */
data class PlayerFix(
    val position: GeoPoint,
    val accuracyMeters: Float,
    val atEpochMillis: Long,
    val isFake: Boolean = false,
)

/**
 * @property endedAtEpochMillis null while the phone is still offline. Before setting it, look for
 * [RideMatches.vehiclesToFollow] once more: their positions show whether a **Pending Ride** is right.
 */
data class OfflinePeriod(
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
)

/**
 * Everything recorded during an **Ongoing Journey**. The lists can be in any order.
 *
 * @property vehicleSightings each reported position of the **Live Vehicles** around the player, and
 * of the ones [RideMatches.vehiclesToFollow] asked for.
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
 */
data class RideMatches(
    val rides: List<MatchedRide>,
    val rejected: List<RejectedRide>,
    val vehiclesToFollow: Set<LiveVehicleId>,
)
