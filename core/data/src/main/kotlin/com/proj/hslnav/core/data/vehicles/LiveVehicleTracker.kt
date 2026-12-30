package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.distanceMetersTo
import com.proj.hslnav.core.network.vehicles.NetworkPositionSource
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition

internal const val VEHICLE_STALE_AFTER_MILLIS = 30_000L
internal const val TRIP_CACHE_GRACE_MILLIS = VEHICLE_STALE_AFTER_MILLIS
internal const val NEARBY_TRACKING_MARGIN_METERS = 100
internal const val NEARBY_EXIT_MARGIN_METERS = 300

/** The vehicles that one collector follows, and which trips it still needs for them. Not thread-safe. */
internal class LiveVehicleTracker {
    private class TrackedVehicle(val latest: NetworkVehiclePosition, val receivedAtMillis: Long)

    private val vehicles = linkedMapOf<NetworkVehicleId, TrackedVehicle>()
    private val tripsLastUsedAtMillis = mutableMapOf<NetworkTripKey, Long>()
    private var activeFilter: NetworkVehicleFilter? = null

    var isConnected = false

    /** Trips that the current vehicles run, each one once. */
    val tripsInUse: Set<NetworkTripKey>
        get() = vehicles.values.mapTo(linkedSetOf()) { it.latest.tripKey }

    /** [tripsInUse], and trips that were in use or remembered within the grace window. */
    val rememberedTrips: Set<NetworkTripKey>
        get() = tripsLastUsedAtMillis.keys

    fun onFilterChanged(filter: NetworkVehicleFilter, nowMillis: Long) {
        activeFilter = filter
        vehicles.values.removeAll { !filter.retains(it.latest) }
        forgetUnusedTrips(nowMillis)
    }

    fun onPosition(
        position: NetworkVehiclePosition,
        nowMillis: Long,
        fallbackFilter: NetworkVehicleFilter? = null,
    ) {
        val filter = activeFilter ?: fallbackFilter
        val previous = vehicles[position.vehicleId]?.latest
        val accepted = when {
            filter == null -> true
            previous == null -> filter.admits(position)
            else -> filter.retains(position)
        }
        if (!accepted) {
            if (previous != null && position.recordedAtEpochMillis > previous.recordedAtEpochMillis) {
                vehicles.remove(position.vehicleId)
            }
            return
        }
        // The feed repeats many messages, and does not promise to keep them in order.
        if (previous == null || position.recordedAtEpochMillis > previous.recordedAtEpochMillis) {
            vehicles[position.vehicleId] = TrackedVehicle(position, nowMillis)
            rememberTrip(position.tripKey, nowMillis)
        }
    }

    /** Starts the grace window of a trip again, also when its vehicle is already gone. */
    fun rememberTrip(key: NetworkTripKey, nowMillis: Long) {
        tripsLastUsedAtMillis[key] = nowMillis
    }

    fun removeStale(nowMillis: Long) {
        vehicles.values.removeAll { nowMillis - it.receivedAtMillis >= VEHICLE_STALE_AFTER_MILLIS }
        forgetUnusedTrips(nowMillis)
    }

    fun snapshot(findTrip: (NetworkTripKey) -> VehicleTrip?): LiveVehicles = LiveVehicles(
        isConnected = isConnected,
        vehicles = vehicles.values.map { it.latest.toDomain(trip = findTrip(it.latest.tripKey)) },
    )

    private fun forgetUnusedTrips(nowMillis: Long) {
        tripsInUse.forEach { rememberTrip(it, nowMillis) }
        tripsLastUsedAtMillis.values.removeAll { nowMillis - it >= TRIP_CACHE_GRACE_MILLIS }
    }
}

private fun NetworkVehicleFilter.admits(position: NetworkVehiclePosition): Boolean =
    matchesFilter(position, marginMeters = NEARBY_TRACKING_MARGIN_METERS)

private fun NetworkVehicleFilter.retains(position: NetworkVehiclePosition): Boolean =
    matchesFilter(position, marginMeters = NEARBY_EXIT_MARGIN_METERS)

private fun NetworkVehicleFilter.matchesFilter(
    position: NetworkVehiclePosition,
    marginMeters: Int,
): Boolean = when (this) {
    is NetworkVehicleFilter.Vehicle -> position.vehicleId == id
    is NetworkVehicleFilter.AnyOf -> filters.any { it.matchesFilter(position, marginMeters) }
    is NetworkVehicleFilter.Around -> {
        val hasValidFilter = latitude in -90.0..90.0 && longitude in -180.0..180.0
        val hasValidPosition = position.latitude in -90.0..90.0 && position.longitude in -180.0..180.0
        if (!hasValidFilter || !hasValidPosition) {
            false
        } else {
            val center = GeoPoint(latitude, longitude)
            val vehiclePoint = GeoPoint(position.latitude, position.longitude)
            center.distanceMetersTo(vehiclePoint) <= radiusMeters + marginMeters
        }
    }
}

private fun NetworkVehiclePosition.toDomain(trip: VehicleTrip?) = LiveVehicle(
    id = LiveVehicleId(vehicleId.operatorId, vehicleId.vehicleNumber),
    mode = mode.toDomain(),
    routeId = tripKey.routeId,
    routeName = routeName,
    directionId = tripKey.directionId,
    position = GeoPoint(latitude, longitude),
    positionSource = when (source) {
        NetworkPositionSource.GPS -> VehiclePositionSource.GPS
        NetworkPositionSource.ODOMETER -> VehiclePositionSource.ODOMETER
        NetworkPositionSource.DEAD_RECKONING -> VehiclePositionSource.DEAD_RECKONING
        NetworkPositionSource.MANUAL -> VehiclePositionSource.MANUAL
    },
    positionAtEpochMillis = recordedAtEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    trip = trip,
)
