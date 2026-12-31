package com.helstop.core.network.vehicles

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehiclePositionSource
import java.time.LocalDate

/** The details that identify one scheduled run to the routing API. */
data class NetworkTripKey(
    val routeId: String,
    val directionId: Int,
    val serviceDate: LocalDate,
    val departureSeconds: Int,
)

data class NetworkVehiclePosition(
    val vehicleId: LiveVehicleId,
    val mode: TransitMode,
    val routeName: String,
    val tripKey: NetworkTripKey,
    val position: GeoPoint,
    val source: VehiclePositionSource,
    val recordedAtEpochMillis: Long,
    val currentStopId: String?,
    val nextStopId: String?,
)
