package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.model.distanceMetersTo

/** Works out how far along its trip a vehicle is. Read sightings in time order. */
internal class StopProgressReader(private val stops: List<VehicleTripStop>, sightings: List<LiveVehicle>) {
    private val indexesById = stops.indices.groupBy { stops[it].location.id }
    private var reachedStop: Int? = null
    private var lastReadAt: Long? = null
    private var hasUnconfirmedJump = false

    private val reportsStops = sightings.any { it.currentStopId != null }

    /** Tells the two ends of a loop apart until the vehicle's progress is known. */
    private val firstCertainStop: Int? = sightings.firstNotNullOfOrNull { sighting ->
        listOfNotNull(sighting.currentStopId, sighting.nextStopId)
            .firstNotNullOfOrNull { indexesById[it]?.singleOrNull() }
    }

    fun read(sighting: LiveVehicle): TrackPoint {
        val stopByFeed = sighting.currentStopId?.let(::indexOf)
            ?.takeIf {
                stops[it].location.position.distanceMetersTo(sighting.position) <=
                    RideLimits.MAX_REPORTED_STOP_METERS
            }
        val nextStop = sighting.nextStopId?.let(::indexOf)
        val stop = stopByFeed ?: stopByPosition(sighting, nextStop)
        val reached = stop ?: nextStop?.minus(1) ?: reachedStop
        val wasJustSeen = lastReadAt?.let { sighting.positionAtEpochMillis - it <= RideLimits.MAX_SIGHTING_GAP_MILLIS }
        advanceTo(reached, wasJustSeen == true)
        lastReadAt = sighting.positionAtEpochMillis
        return TrackPoint(
            atMillis = sighting.positionAtEpochMillis,
            position = sighting.position,
            reachedStop = reachedStop,
            isAtStop = stop != null && stop == reachedStop,
        )
    }

    /** Vehicles do not go back, so an earlier stop is a mistake, and so is a jump seen only once. */
    private fun advanceTo(stop: Int?, wasJustSeen: Boolean) {
        val current = reachedStop
        val isJump = wasJustSeen && current != null && stop != null && stop > current + 1
        if (!isJump || hasUnconfirmedJump) {
            reachedStop = maxOf(stop ?: UNKNOWN, current ?: UNKNOWN).takeIf { it != UNKNOWN }
        }
        hasUnconfirmedJump = isJump && !hasUnconfirmedJump
    }

    /** A loop has the same **Stop** more than once. The nearest one ahead is meant. */
    private fun indexOf(stopId: String): Int? {
        val indexes = indexesById[stopId].orEmpty()
        val reached = reachedStop
        return when {
            reached != null -> indexes.firstOrNull { it >= reached }
            indexes.size <= 1 -> indexes.firstOrNull()
            else -> firstCertainStop?.let { certain -> indexes.lastOrNull { it <= certain } }
        }
    }

    /** Not every vehicle reports the **Stop** it is at, and the platform can differ from the trip's. */
    private fun stopByPosition(sighting: LiveVehicle, nextStop: Int?): Int? {
        val around = nextStop ?: reachedStop?.plus(1)
        if (around == null || (reportsStops && sighting.currentStopId == null)) return null
        return listOf(around - 1, around)
            .filter { it in stops.indices }
            .minByOrNull { stops[it].location.position.distanceMetersTo(sighting.position) }
            ?.takeIf {
                stops[it].location.position.distanceMetersTo(sighting.position) <= RideLimits.VEHICLE_AT_STOP_METERS
            }
    }

    private companion object {
        /** Before the first stop, the last one reached is -1. */
        const val UNKNOWN = -2
    }
}
