package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.network.vehicles.NetworkPositionSource
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition

internal const val VEHICLE_STALE_AFTER_MILLIS = 30_000L
internal const val TRIP_RETRY_DELAY_MILLIS = 30_000L

internal sealed interface TripLookup {
    data object Pending : TripLookup

    data class Found(val trip: VehicleTrip) : TripLookup

    /** Asking again would give the same answer. */
    data object Unavailable : TripLookup

    data class Failed(val atMillis: Long) : TripLookup
}

/** What one collector knows about its vehicles. Not thread-safe. */
internal class LiveVehicleTracker {
    private class TrackedVehicle(val latest: NetworkVehiclePosition, val receivedAtMillis: Long)

    private val vehicles = linkedMapOf<NetworkVehicleId, TrackedVehicle>()
    private val trips = mutableMapOf<NetworkTripKey, TripLookup>()

    var isConnected = false

    fun onPosition(position: NetworkVehiclePosition, nowMillis: Long) {
        // The feed repeats many messages, and does not promise to keep them in order.
        val previous = vehicles[position.vehicleId]?.latest
        if (previous == null || position.recordedAtEpochMillis > previous.recordedAtEpochMillis) {
            vehicles[position.vehicleId] = TrackedVehicle(position, nowMillis)
        }
    }

    fun onTripLookup(key: NetworkTripKey, result: TripLookup) {
        trips[key] = result
    }

    fun removeStale(nowMillis: Long) {
        vehicles.values.removeAll { nowMillis - it.receivedAtMillis >= VEHICLE_STALE_AFTER_MILLIS }
        val currentTrips = vehicles.values.mapTo(hashSetOf()) { it.latest.tripKey }
        trips.keys.retainAll { it in currentTrips }
    }

    /** Returns the trips that need a lookup now, and marks them as pending. */
    fun takeTripsToLookUp(nowMillis: Long): List<NetworkTripKey> =
        vehicles.values.map { it.latest.tripKey }.distinct()
            .filter { key ->
                val lookup = trips[key]
                lookup == null ||
                    (lookup is TripLookup.Failed && nowMillis - lookup.atMillis >= TRIP_RETRY_DELAY_MILLIS)
            }
            .onEach { trips[it] = TripLookup.Pending }

    fun snapshot(): LiveVehicles = LiveVehicles(
        isConnected = isConnected,
        vehicles = vehicles.values.map { vehicle ->
            vehicle.latest.toDomain(trip = (trips[vehicle.latest.tripKey] as? TripLookup.Found)?.trip)
        },
    )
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
