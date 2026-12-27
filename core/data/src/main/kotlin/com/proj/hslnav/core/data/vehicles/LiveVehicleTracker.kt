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
internal const val TRIP_RETRY_DELAY_MILLIS = 30_000L
internal const val TRIP_CACHE_GRACE_MILLIS = VEHICLE_STALE_AFTER_MILLIS
internal const val NEARBY_TRACKING_MARGIN_METERS = 100
internal const val NEARBY_EXIT_MARGIN_METERS = 300

internal sealed interface TripLookup {
    data object Pending : TripLookup

    /** @property isReused true when Digitransit was not asked again. */
    data class Found(val trip: VehicleTrip, val isReused: Boolean = false) : TripLookup

    /** Asking again would give the same answer. */
    data class Unavailable(val cause: String? = null) : TripLookup

    data class Failed(val retryAtMillis: Long, val cause: String? = null) : TripLookup

    data class RateLimited(val retryAtMillis: Long) : TripLookup
}

/** What one collector knows about its vehicles. Not thread-safe. */
internal class LiveVehicleTracker {
    private class TrackedVehicle(val latest: NetworkVehiclePosition, val receivedAtMillis: Long)

    private class CachedTripLookup(val lookup: TripLookup, var lastReferencedAtMillis: Long)

    private val vehicles = linkedMapOf<NetworkVehicleId, TrackedVehicle>()
    private val trips = mutableMapOf<NetworkTripKey, CachedTripLookup>()
    private var activeFilter: NetworkVehicleFilter? = null
    private var rateLimitedUntilMillis: Long = 0L

    var isConnected = false

    fun onFilterChanged(filter: NetworkVehicleFilter, nowMillis: Long) {
        activeFilter = filter
        vehicles.values.removeAll { !filter.retains(it.latest) }
        pruneUnusedTrips(nowMillis)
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
            trips[position.tripKey]?.lastReferencedAtMillis = nowMillis
        }
    }

    fun onTripLookup(key: NetworkTripKey, result: TripLookup, nowMillis: Long) {
        if (result is TripLookup.RateLimited) {
            rateLimitedUntilMillis = maxOf(rateLimitedUntilMillis, result.retryAtMillis)
        }
        val existing = trips[key]?.lookup
        if (existing is TripLookup.Found && result !is TripLookup.Found) {
            trips[key] = CachedTripLookup(existing, nowMillis)
            return
        }
        val stored = when (result) {
            is TripLookup.RateLimited -> TripLookup.Failed(result.retryAtMillis)
            else -> result
        }
        trips[key] = CachedTripLookup(stored, nowMillis)
    }

    /**
     * Fills in trips that are already known, because they need neither a request nor its limits.
     * [findKnown] is asked about every current trip, so those in use stay known. Returns the new ones.
     * Trips being looked up are left alone, because their own answer is on its way.
     */
    fun useKnownTrips(nowMillis: Long, findKnown: (NetworkTripKey) -> VehicleTrip?): Map<NetworkTripKey, VehicleTrip> {
        val known = vehicles.values.map { it.latest.tripKey }.distinct().mapNotNull { key ->
            findKnown(key)?.let { key to it }
        }
        return known.filter { (key, _) ->
            val lookup = trips[key]?.lookup
            lookup !is TripLookup.Found && lookup !is TripLookup.Pending
        }.toMap().onEach { (key, trip) ->
            trips[key] = CachedTripLookup(TripLookup.Found(trip, isReused = true), nowMillis)
        }
    }

    fun removeStale(nowMillis: Long) {
        vehicles.values.removeAll { nowMillis - it.receivedAtMillis >= VEHICLE_STALE_AFTER_MILLIS }
        pruneUnusedTrips(nowMillis)
    }

    /** Returns up to [maxCount] trips that need a lookup now, and marks them as pending. */
    fun takeTripsToLookUp(
        nowMillis: Long,
        maxCount: Int,
        sharedRateLimitedUntilMillis: Long = 0L,
    ): List<NetworkTripKey> {
        val blockedUntil = maxOf(rateLimitedUntilMillis, sharedRateLimitedUntilMillis)
        if (maxCount <= 0 || nowMillis < blockedUntil) return emptyList()
        return vehicles.values.asSequence()
            .map { it.latest.tripKey }
            .distinct()
            .filter { key ->
                val lookup = trips[key]?.lookup
                lookup == null ||
                    (lookup is TripLookup.Failed && nowMillis >= lookup.retryAtMillis)
            }
            .take(maxCount)
            .toList()
            .onEach { trips[it] = CachedTripLookup(TripLookup.Pending, nowMillis) }
    }

    fun snapshot(): LiveVehicles = LiveVehicles(
        isConnected = isConnected,
        vehicles = vehicles.values.map { vehicle ->
            vehicle.latest.toDomain(trip = (trips[vehicle.latest.tripKey]?.lookup as? TripLookup.Found)?.trip)
        },
    )

    private fun pruneUnusedTrips(nowMillis: Long) {
        val currentTrips = vehicles.values.mapTo(hashSetOf()) { it.latest.tripKey }
        trips.forEach { (key, entry) ->
            if (key in currentTrips) entry.lastReferencedAtMillis = nowMillis
        }
        trips.entries.removeAll { (key, entry) ->
            val expired = nowMillis - entry.lastReferencedAtMillis >= TRIP_CACHE_GRACE_MILLIS
            key !in currentTrips && entry.lookup !is TripLookup.Pending && expired
        }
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
