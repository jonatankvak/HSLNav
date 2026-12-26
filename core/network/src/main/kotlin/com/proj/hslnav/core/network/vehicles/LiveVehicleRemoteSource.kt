package com.proj.hslnav.core.network.vehicles

import kotlinx.coroutines.flow.Flow

interface LiveVehicleRemoteSource {
    /**
     * Opens one connection per collector and keeps it only while collected. A new filter replaces
     * the previous one on the same connection. Fails with
     * [com.proj.hslnav.core.network.NetworkFailure.Transport] when the connection cannot be made
     * or is lost, and never reconnects by itself.
     */
    fun observeVehicles(filters: Flow<NetworkVehicleFilter>): Flow<NetworkVehicleFeedEvent>
}

sealed interface NetworkVehicleFilter {
    /** Every vehicle within [radiusMeters], and some just outside it. */
    data class Around(
        val latitude: Double,
        val longitude: Double,
        val radiusMeters: Int,
    ) : NetworkVehicleFilter

    data class Vehicle(val id: NetworkVehicleId) : NetworkVehicleFilter

    /** Every vehicle that matches at least one of [filters]. */
    data class AnyOf(val filters: List<NetworkVehicleFilter>) : NetworkVehicleFilter
}

sealed interface NetworkVehicleFeedEvent {
    /** The feed accepted the first filter. Positions follow as vehicles report them. */
    data object Connected : NetworkVehicleFeedEvent

    data class PositionReceived(val position: NetworkVehiclePosition) : NetworkVehicleFeedEvent
}
