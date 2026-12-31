package com.proj.hslnav.core.database.journey.internal

import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import com.proj.hslnav.core.database.internal.enumValueOrNull
import com.proj.hslnav.core.database.internal.toTransitLocationKind
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import java.time.LocalDate

internal fun Journey.toEntities() = JourneyWithDetails(
    journey = JourneyEntity(
        id = id,
        title = title,
        source = source.name,
        startedAtEpochMillis = startedAtEpochMillis,
        finishedAtEpochMillis = finishedAtEpochMillis,
    ),
    visitedStops = visitedStops.mapIndexed { index, stop -> stop.toEntity(id, sequenceIndex = index) },
    pathPoints = path.mapIndexed { index, point ->
        JourneyPathPointEntity(
            journeyId = id,
            sequenceIndex = index,
            latitude = point.position.latitude,
            longitude = point.position.longitude,
            recordedAtEpochMillis = point.recordedAtEpochMillis,
        )
    },
    rides = rides.mapIndexed { index, ride -> ride.toEntity(id, sequenceIndex = index) },
)

internal fun JourneyWithDetails.toDomain() = Journey(
    id = journey.id,
    title = journey.title,
    source = enumValueOrNull<JourneySource>(journey.source) ?: JourneySource.LIVE_GPS,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    finishedAtEpochMillis = journey.finishedAtEpochMillis,
    visitedStops = visitedStops
        .sortedBy(JourneyVisitedStopEntity::sequenceIndex)
        .map(JourneyVisitedStopEntity::toDomain),
    path = pathPoints
        .sortedBy(JourneyPathPointEntity::sequenceIndex)
        .map { JourneyPathPoint(GeoPoint(it.latitude, it.longitude), it.recordedAtEpochMillis) },
    rides = rides.sortedBy(JourneyRideEntity::sequenceIndex).map(JourneyRideEntity::toDomain),
)

private fun JourneyVisitedStop.toEntity(journeyId: String, sequenceIndex: Int) = JourneyVisitedStopEntity(
    journeyId = journeyId,
    sequenceIndex = sequenceIndex,
    stopId = stopId,
    stopName = stopName,
    stopLatitude = stopPosition.latitude,
    stopLongitude = stopPosition.longitude,
    stopKind = stopKind.name,
    modesCsv = modes.encodeModesCsv(),
    visitedAtEpochMillis = visitedAtEpochMillis,
    parentStationId = parentStationId,
    parentStationName = parentStationName,
    parentStationLatitude = parentStationPosition?.latitude,
    parentStationLongitude = parentStationPosition?.longitude,
)

private fun JourneyVisitedStopEntity.toDomain(): JourneyVisitedStop {
    val stopModes = modesCsv.decodeModesCsv()
    val parentStation = parentStationOrNull(stopModes)
    return JourneyVisitedStop(
        stopId = stopId,
        stopName = stopName,
        stopPosition = GeoPoint(stopLatitude, stopLongitude),
        stopKind = stopKind.toTransitLocationKind(),
        modes = stopModes,
        visitedAtEpochMillis = visitedAtEpochMillis,
        parentStationId = parentStation?.id,
        parentStationName = parentStation?.name,
        parentStationPosition = parentStation?.position,
    )
}

/** The parent **Station** of the **Stop**, or null unless all of its columns are filled. */
private fun JourneyVisitedStopEntity.parentStationOrNull(modes: Set<TransitMode>): TransitLocation? {
    if (parentStationId.isNullOrBlank() || parentStationName.isNullOrBlank()) return null
    return if (parentStationLatitude != null && parentStationLongitude != null) {
        TransitLocation(
            id = parentStationId,
            name = parentStationName,
            position = GeoPoint(parentStationLatitude, parentStationLongitude),
            kind = TransitLocationKind.STATION,
            modes = modes,
        )
    } else {
        null
    }
}

private fun JourneyRide.toEntity(journeyId: String, sequenceIndex: Int) = JourneyRideEntity(
    journeyId = journeyId,
    sequenceIndex = sequenceIndex,
    mode = mode?.name,
    routeId = vehicle?.routeId,
    routeName = vehicle?.routeName,
    directionId = vehicle?.directionId,
    tripId = vehicle?.tripId,
    serviceDate = vehicle?.serviceDate?.toString(),
    boardingStopId = boardingStopId,
    boardedAtEpochMillis = boardedAtEpochMillis,
    exitStopId = exitStopId,
    exitedAtEpochMillis = exitedAtEpochMillis,
)

private fun JourneyRideEntity.toDomain(): JourneyRide {
    val rideMode = mode?.let { enumValueOrNull<TransitMode>(it) }
    return JourneyRide(
        vehicle = rideMode?.let(::toVehicleOrNull),
        boardingStopId = boardingStopId,
        boardedAtEpochMillis = boardedAtEpochMillis,
        exitStopId = exitStopId,
        exitedAtEpochMillis = exitedAtEpochMillis,
        mode = rideMode,
    )
}

private fun JourneyRideEntity.toVehicleOrNull(mode: TransitMode): JourneyRideVehicle? {
    if (routeId == null || directionId == null) return null
    return JourneyRideVehicle(
        mode = mode,
        routeId = routeId,
        routeName = routeName.orEmpty(),
        directionId = directionId,
        tripId = tripId,
        serviceDate = serviceDate?.let(LocalDate::parse),
    )
}
