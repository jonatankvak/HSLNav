package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.distanceMetersTo
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition

internal const val VEHICLE_STALE_AFTER_MILLIS = 30_000L
internal const val NEARBY_TRACKING_MARGIN_METERS = 100
internal const val NEARBY_EXIT_MARGIN_METERS = 300

/** The vehicles that one collector follows. Not thread-safe. */
internal class LiveVehicleTracker {
    private class TrackedVehicle(val latest: NetworkVehiclePosition, val receivedAtMillis: Long)

    private val vehicles = linkedMapOf<LiveVehicleId, TrackedVehicle>()
    private var activeFilter: NetworkVehicleFilter? = null

    var isConnected = false

    /** Trips that the current vehicles run, each one once. */
    val tripsInUse: Set<NetworkTripKey>
        get() = vehicles.values.mapTo(linkedSetOf()) { it.latest.tripKey }

    fun onFilterChanged(filter: NetworkVehicleFilter) {
        activeFilter = filter
        vehicles.values.removeAll { !filter.retains(it.latest) }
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
        }
    }

    fun removeStale(nowMillis: Long) {
        vehicles.values.removeAll { nowMillis - it.receivedAtMillis >= VEHICLE_STALE_AFTER_MILLIS }
    }

    fun snapshot(findTrip: (NetworkTripKey) -> VehicleTrip?): LiveVehicles = LiveVehicles(
        isConnected = isConnected,
        vehicles = vehicles.values.map { it.latest.toLiveVehicle(trip = findTrip(it.latest.tripKey)) },
    )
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
    is NetworkVehicleFilter.Around -> center.distanceMetersTo(position.position) <= radiusMeters + marginMeters
}

private fun NetworkVehiclePosition.toLiveVehicle(trip: VehicleTrip?) = LiveVehicle(
    id = vehicleId,
    mode = mode,
    routeId = tripKey.routeId,
    routeName = routeName,
    directionId = tripKey.directionId,
    position = position,
    positionSource = source,
    positionAtEpochMillis = recordedAtEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    trip = trip,
)
