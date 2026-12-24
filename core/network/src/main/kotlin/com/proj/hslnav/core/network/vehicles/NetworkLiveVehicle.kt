package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.network.NetworkTransitMode

/** Identifies a physical vehicle. Vehicle numbers alone can repeat between operators. */
data class NetworkVehicleId(
    val operatorId: Int,
    val vehicleNumber: Int,
)

/** The details that identify one scheduled run, in the form the routing API expects. */
data class NetworkTripKey(
    val routeId: String,
    val directionId: Int,
    val serviceDate: String,
    val departureSeconds: Int,
)

data class NetworkVehiclePosition(
    val vehicleId: NetworkVehicleId,
    val mode: NetworkTransitMode,
    val routeName: String,
    val tripKey: NetworkTripKey,
    val latitude: Double,
    val longitude: Double,
    val source: NetworkPositionSource,
    val recordedAtEpochMillis: Long,
    val currentStopId: String?,
    val nextStopId: String?,
)

enum class NetworkPositionSource {
    GPS,
    ODOMETER,
    DEAD_RECKONING,
    MANUAL,
}
