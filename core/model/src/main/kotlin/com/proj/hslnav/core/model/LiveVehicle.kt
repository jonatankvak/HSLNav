package com.proj.hslnav.core.model

import java.time.LocalDate

/** Identifies a physical vehicle. Vehicle numbers alone can repeat between operators. */
data class LiveVehicleId(
    val operatorId: Int,
    val vehicleNumber: Int,
)

/**
 * A **Live Vehicle**: an HSL vehicle that is reporting its position while it runs a **Vehicle Trip**.
 *
 * Coupled Metro units report separately, so two vehicles can share one trip.
 *
 * @property directionId 0 or 1, as in GTFS.
 * @property positionAtEpochMillis when the vehicle was at [position], by the vehicle's own clock.
 * @property currentStopId the **Stop** the vehicle is at, or null between **Stops**.
 * @property nextStopId null after the last **Stop** and outside the **HSL Service Area**.
 * @property trip null until it has been looked up, and for vehicles HSL's timetable does not know.
 */
data class LiveVehicle(
    val id: LiveVehicleId,
    val mode: TransitMode,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val position: GeoPoint,
    val positionSource: VehiclePositionSource,
    val positionAtEpochMillis: Long,
    val currentStopId: String?,
    val nextStopId: String?,
    val trip: VehicleTrip?,
)

/** How a vehicle worked out its position. HSL does not document the accuracy of any of them. */
enum class VehiclePositionSource {
    GPS,
    ODOMETER,

    /** Estimated from movement where GPS is missing, such as in tunnels. */
    DEAD_RECKONING,

    /** Set by the operator's own system. Metro uses this above and below ground. */
    MANUAL,
}

/**
 * A **Vehicle Trip**: one scheduled run of a route, with every **Stop** in travel order.
 *
 * @property id repeats on other days, so it identifies a single run only together with [serviceDate].
 * @property serviceDate the operating day, which continues past midnight.
 */
data class VehicleTrip(
    val id: String,
    val serviceDate: LocalDate,
    val stops: List<VehicleTripStop>,
)

data class VehicleTripStop(
    val location: TransitLocation,
    val parentStation: TransitLocation?,
) {
    /** The **Transit Location** that counts: the **Station**, or the **Stop** itself when it has none. */
    val transitLocationId: String get() = parentStation?.id ?: location.id
}

/**
 * The vehicles known right now. While [isConnected] is false, [vehicles] keeps the last known ones
 * until their positions are too old.
 */
data class LiveVehicles(
    val isConnected: Boolean,
    val vehicles: List<LiveVehicle>,
)
