package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Saved by one app version and possibly read by the next, so unknown fields are ignored and new
// fields need a default.
private val storedJson = Json { ignoreUnknownKeys = true }

/** How the **Ongoing Journey** ended. */
internal data class OngoingJourneyOutcome(
    val acceptedJourneyId: String?,
    val rejected: List<RejectedRide>,
)

@Serializable
private data class StoredOutcome(
    val acceptedJourneyId: String? = null,
    val rejected: List<StoredRejection> = emptyList(),
)

@Serializable
private data class StoredRejection(
    val reason: String,
    val startedAt: Long,
    val endedAt: Long,
    val vehicle: StoredVehicle? = null,
)

@Serializable
private data class StoredVehicle(
    val operatorId: Int,
    val number: Int,
    val mode: String,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val tripId: String? = null,
    val serviceDate: String? = null,
)

@Serializable
private data class StoredTripStop(val location: StoredLocation, val parent: StoredLocation? = null)

@Serializable
private data class StoredLocation(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modes: List<String>,
)

internal fun OngoingJourneyOutcome.encode(): String = storedJson.encodeToString(
    StoredOutcome(
        acceptedJourneyId = acceptedJourneyId,
        rejected = rejected.map { ride ->
            StoredRejection(
                reason = ride.reason.name,
                startedAt = ride.startedAtEpochMillis,
                endedAt = ride.endedAtEpochMillis,
                vehicle = ride.vehicle?.toStored(),
            )
        },
    ),
)

internal fun decodeOutcome(text: String): OngoingJourneyOutcome {
    val stored = storedJson.decodeFromString<StoredOutcome>(text)
    return OngoingJourneyOutcome(
        acceptedJourneyId = stored.acceptedJourneyId,
        rejected = stored.rejected.map { ride ->
            RejectedRide(
                vehicle = ride.vehicle?.toDomain(),
                reason = RideRejectionReason.valueOf(ride.reason),
                startedAtEpochMillis = ride.startedAt,
                endedAtEpochMillis = ride.endedAt,
            )
        },
    )
}

internal fun encodeTripStops(stops: List<VehicleTripStop>): String = storedJson.encodeToString(
    stops.map { StoredTripStop(it.location.toStored(), it.parentStation?.toStored()) },
)

internal fun decodeTripStops(text: String): List<VehicleTripStop> =
    storedJson.decodeFromString<List<StoredTripStop>>(text)
        .map { VehicleTripStop(it.location.toDomain(), it.parent?.toDomain()) }

private fun RideVehicle.toStored() = StoredVehicle(
    operatorId = id.operatorId,
    number = id.vehicleNumber,
    mode = mode.name,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    tripId = tripId,
    serviceDate = serviceDate?.toString(),
)

private fun StoredVehicle.toDomain() = RideVehicle(
    id = LiveVehicleId(operatorId, number),
    mode = TransitMode.valueOf(mode),
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    tripId = tripId,
    serviceDate = serviceDate?.let(LocalDate::parse),
)

private fun TransitLocation.toStored() = StoredLocation(
    id = id,
    name = name,
    latitude = position.latitude,
    longitude = position.longitude,
    kind = kind.name,
    modes = modes.map(TransitMode::name),
)

private fun StoredLocation.toDomain() = TransitLocation(
    id = id,
    name = name,
    position = GeoPoint(latitude, longitude),
    kind = TransitLocationKind.valueOf(kind),
    modes = modes.mapTo(linkedSetOf(), TransitMode::valueOf),
)
