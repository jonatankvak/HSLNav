package com.proj.hslnav.core.database.ongoing.internal

import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import java.time.DateTimeException
import java.time.LocalDate

internal fun OngoingJourneyWithLog.toDomain(): SavedOngoingJourney {
    val tripsByKey = trips.associate { (it.tripId to it.serviceDate) to readOrNull(it::toDomain) }
    return SavedOngoingJourney(
        id = journey.id,
        startedAtEpochMillis = journey.startedAtEpochMillis,
        finishedAtEpochMillis = journey.finishedAtEpochMillis,
        outcome = journey.outcome?.let { text ->
            readOrNull { decodeOutcome(text) } ?: OngoingJourneyOutcome(null, emptyList())
        },
        fixes = fixes.sortedBy(OngoingJourneyFixEntity::rowId).mapNotNull { readOrNull(it::toDomain) },
        sightings = sightings.sortedBy(OngoingJourneySightingEntity::rowId).mapNotNull {
            readOrNull { it.toDomain(tripsByKey[it.tripId to it.serviceDate]) }
        },
        offlinePeriods = offlinePeriods.sortedBy(OngoingJourneyOfflinePeriodEntity::rowId)
            .map { OfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
        answers = answers.sortedBy(OngoingJourneyAnswerEntity::rowId).mapNotNull { readOrNull(it::toDomain) },
    )
}

/** Null when another app version saved something this one does not know. */
private inline fun <T> readOrNull(read: () -> T): T? = try {
    read()
} catch (_: IllegalArgumentException) {
    null
} catch (_: DateTimeException) {
    null
}

internal fun PlayerFix.toEntity(journeyId: String) = OngoingJourneyFixEntity(
    journeyId = journeyId,
    latitude = position.latitude,
    longitude = position.longitude,
    accuracyMeters = accuracyMeters,
    atEpochMillis = atEpochMillis,
    isFake = isFake,
)

private fun OngoingJourneyFixEntity.toDomain() = PlayerFix(
    position = GeoPoint(latitude, longitude),
    accuracyMeters = accuracyMeters,
    atEpochMillis = atEpochMillis,
    isFake = isFake,
)

internal fun LiveVehicle.toEntity(journeyId: String) = OngoingJourneySightingEntity(
    journeyId = journeyId,
    operatorId = id.operatorId,
    vehicleNumber = id.vehicleNumber,
    mode = mode.name,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    latitude = position.latitude,
    longitude = position.longitude,
    positionSource = positionSource.name,
    atEpochMillis = positionAtEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    tripId = trip?.id,
    serviceDate = trip?.serviceDate?.toString(),
)

private fun OngoingJourneySightingEntity.toDomain(trip: VehicleTrip?) = LiveVehicle(
    id = LiveVehicleId(operatorId, vehicleNumber),
    mode = TransitMode.valueOf(mode),
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    position = GeoPoint(latitude, longitude),
    positionSource = VehiclePositionSource.valueOf(positionSource),
    positionAtEpochMillis = atEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    trip = trip,
)

internal fun VehicleTrip.toEntity(journeyId: String) = OngoingJourneyTripEntity(
    journeyId = journeyId,
    tripId = id,
    serviceDate = serviceDate.toString(),
    stops = encodeTripStops(stops),
)

private fun OngoingJourneyTripEntity.toDomain() = VehicleTrip(
    id = tripId,
    serviceDate = LocalDate.parse(serviceDate),
    stops = decodeTripStops(stops),
)

internal fun OfflinePeriod.toEntity(journeyId: String) = OngoingJourneyOfflinePeriodEntity(
    journeyId = journeyId,
    startedAtEpochMillis = startedAtEpochMillis,
    endedAtEpochMillis = endedAtEpochMillis,
)
