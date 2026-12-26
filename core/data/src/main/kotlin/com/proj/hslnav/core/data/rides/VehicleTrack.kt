package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import kotlin.math.abs

/** @property reachedStop index of the last **Stop** reached, or null when it is not known. */
internal data class TrackPoint(
    val atMillis: Long,
    val position: GeoPoint,
    val reachedStop: Int?,
    val isAtStop: Boolean,
) {
    fun reached(stop: Int): Boolean = reachedStop != null && reachedStop >= stop
}

/** One vehicle during one **Vehicle Trip**. */
internal class VehicleTrack(sightings: List<LiveVehicle>, trip: VehicleTrip?) {
    val stops: List<VehicleTripStop> = trip?.stops.orEmpty()

    val vehicle: RideVehicle = sightings.first().let {
        RideVehicle(
            id = it.id,
            mode = it.mode,
            routeId = it.routeId,
            routeName = it.routeName,
            directionId = it.directionId,
            tripId = trip?.id,
            serviceDate = trip?.serviceDate,
        )
    }

    val points: List<TrackPoint> = sightings.withStopProgress(stops)

    /** Null when the vehicle was not seen around that time. */
    fun positionAt(atMillis: Long): GeoPoint? {
        val next = indexAfter(atMillis)
        return if (isReportedAround(atMillis)) {
            between(points[next - 1], points[next], atMillis)
        } else {
            listOfNotNull(points.getOrNull(next - 1), points.getOrNull(next))
                .minByOrNull { abs(it.atMillis - atMillis) }
                ?.takeIf { abs(it.atMillis - atMillis) <= RideLimits.MAX_SIGHTING_AGE_MILLIS }
                ?.position
        }
    }

    /** True when the vehicle was seen both shortly before and shortly after. */
    fun isReportedAround(atMillis: Long): Boolean {
        val next = indexAfter(atMillis)
        val before = points.getOrNull(next - 1)
        val after = points.getOrNull(next)
        return before != null &&
            after != null &&
            after.atMillis - before.atMillis <= RideLimits.MAX_SIGHTING_GAP_MILLIS
    }

    fun reachedStopAt(atMillis: Long): Int? = points.getOrNull(indexAfter(atMillis) - 1)?.reachedStop

    /** Vehicles can pass a **Stop** without halting. */
    fun firstStopBetween(startMillis: Long, endMillis: Long): Int? {
        val between = points.filter { it.atMillis in startMillis..endMillis }
        val reachedBefore = between.firstOrNull()?.reachedStop ?: -1
        return between.firstOrNull { it.isAtStop || it.reached(reachedBefore + 1) }?.reachedStop
    }

    fun isAtStopAt(atMillis: Long): Boolean = points.getOrNull(indexAfter(atMillis) - 1)?.isAtStop == true

    /** When the vehicle was first seen at or past the **Stop**. */
    fun reachedAtMillis(stop: Int): Long? = points.firstOrNull { it.reached(stop) }?.atMillis

    /** Like [reachedAtMillis], but null when the vehicle arrived during a gap in the sightings. */
    fun arrivalSeenAt(stop: Int): Long? {
        val index = points.indexOfFirst { it.reached(stop) }
        val point = points.getOrNull(index)
        val previous = points.getOrNull(index - 1)
        val isSeen = point != null &&
            if (previous == null) {
                point.isAtStop && point.reachedStop == stop
            } else {
                point.atMillis - previous.atMillis <= RideLimits.MAX_ARRIVAL_GAP_MILLIS
            }
        return point?.atMillis?.takeIf { isSeen }
    }

    /** When the vehicle was last seen at the **Stop**. */
    fun leftAtMillis(stop: Int): Long? = points.lastOrNull { it.isAtStop && it.reachedStop == stop }?.atMillis

    /** The feed stops reporting a trip soon after its last **Stop**. */
    fun endedBefore(atMillis: Long): Boolean = hasReachedEndBy(atMillis - RideLimits.EARLY_TOLERANCE_MILLIS)

    /** True when the vehicle was last seen at the end of its trip, before the given time. */
    fun hasReachedEndBy(atMillis: Long): Boolean {
        val last = points.last()
        return stops.isNotEmpty() && last.reachedStop == stops.lastIndex && atMillis > last.atMillis
    }

    private fun indexAfter(atMillis: Long): Int {
        val found = points.binarySearchBy(atMillis) { it.atMillis }
        return if (found >= 0) found + 1 else -found - 1
    }
}

private fun between(before: TrackPoint, after: TrackPoint, atMillis: Long): GeoPoint {
    val span = after.atMillis - before.atMillis
    val share = if (span == 0L) 0.0 else (atMillis - before.atMillis).toDouble() / span
    return GeoPoint(
        latitude = before.position.latitude + (after.position.latitude - before.position.latitude) * share,
        longitude = before.position.longitude + (after.position.longitude - before.position.longitude) * share,
    )
}

/** Splits the sightings into one track for each vehicle and trip. */
internal fun List<LiveVehicle>.toTracks(): List<VehicleTrack> =
    groupBy(LiveVehicle::id).values.flatMap { sightings ->
        val tracks = mutableListOf<TripSightings>()
        sightings.distinctBy(LiveVehicle::positionAtEpochMillis)
            .sortedBy(LiveVehicle::positionAtEpochMillis)
            .forEach { sighting ->
                if (tracks.lastOrNull()?.add(sighting) != true) tracks += TripSightings(sighting)
            }
        tracks.map { VehicleTrack(it.sightings, it.trip) }
    }

/** A trip is null until it has been looked up, which can take a few seconds. */
private class TripSightings(first: LiveVehicle) {
    val sightings = mutableListOf(first)
    var trip: VehicleTrip? = first.trip
        private set

    /** False when the sighting belongs to another trip. */
    fun add(sighting: LiveVehicle): Boolean {
        val last = sightings.last()
        val isSameTrip = if (trip == null || sighting.trip == null) {
            sighting.positionAtEpochMillis - last.positionAtEpochMillis <= RideLimits.MAX_UNKNOWN_TRIP_GAP_MILLIS
        } else {
            trip == sighting.trip
        }
        val belongs = isSameTrip && last.routeId == sighting.routeId && last.directionId == sighting.directionId
        if (belongs) {
            sightings += sighting
            trip = trip ?: sighting.trip
        }
        return belongs
    }
}

private fun List<LiveVehicle>.withStopProgress(stops: List<VehicleTripStop>): List<TrackPoint> {
    val reader = StopProgressReader(stops, sightings = this)
    return map(reader::read)
}
