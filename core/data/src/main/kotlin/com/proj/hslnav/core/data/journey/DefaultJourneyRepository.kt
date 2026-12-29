package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.data.toTransitLocationKind
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.journey.StoredJourney
import com.proj.hslnav.core.database.journey.StoredJourneyPathPoint
import com.proj.hslnav.core.database.journey.StoredJourneyRide
import com.proj.hslnav.core.database.journey.StoredJourneyStop
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitMode
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DefaultJourneyRepository @Inject constructor(
    private val durableStore: JourneyDurableStore,
) : JourneyRepository {
    override fun observeJourneys(): Flow<List<Journey>> =
        durableStore.observeJourneys().map { rows -> rows.map(StoredJourney::toDomain) }

    override suspend fun getJourneys(): List<Journey> =
        durableStore.getJourneys().map(StoredJourney::toDomain)

    override suspend fun getJourneyById(id: String): Journey? =
        durableStore.getJourneyById(id)?.toDomain()

    override suspend fun saveAcceptedJourney(journey: Journey): Result<Unit> = try {
        durableStore.saveAcceptedJourney(journey.toStored())
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    override suspend fun resetAllJourneys(): Result<Unit> = try {
        durableStore.resetAllJourneys()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}

private fun Journey.toStored(): StoredJourney = StoredJourney(
    id = id,
    title = title,
    source = source.name,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    visitedStops = visitedStops.map { stop ->
        StoredJourneyStop(
            stopId = stop.stopId,
            stopName = stop.stopName,
            stopLatitude = stop.stopPosition.latitude,
            stopLongitude = stop.stopPosition.longitude,
            stopKind = stop.stopKind.name,
            modes = stop.modes.mapTo(linkedSetOf(), TransitMode::name),
            visitedAtEpochMillis = stop.visitedAtEpochMillis,
            parentStationId = stop.parentStationId,
            parentStationName = stop.parentStationName,
            parentStationLatitude = stop.parentStationPosition?.latitude,
            parentStationLongitude = stop.parentStationPosition?.longitude,
        )
    },
    pathPoints = path.map { point ->
        StoredJourneyPathPoint(
            latitude = point.position.latitude,
            longitude = point.position.longitude,
            recordedAtEpochMillis = point.recordedAtEpochMillis,
        )
    },
    rides = rides.map(JourneyRide::toStored),
)

private fun JourneyRide.toStored() = StoredJourneyRide(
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

private fun StoredJourney.toDomain(): Journey = Journey(
    id = id,
    title = title,
    source = JourneySource.entries.firstOrNull { it.name == source } ?: JourneySource.LIVE_GPS,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    visitedStops = visitedStops.map(StoredJourneyStop::toDomain),
    path = pathPoints.map { point ->
        JourneyPathPoint(
            position = GeoPoint(point.latitude, point.longitude),
            recordedAtEpochMillis = point.recordedAtEpochMillis,
        )
    },
    rides = rides.map(StoredJourneyRide::toDomain),
)

private fun StoredJourneyRide.toDomain() = JourneyRide(
    vehicle = toVehicleOrNull(),
    boardingStopId = boardingStopId,
    boardedAtEpochMillis = boardedAtEpochMillis,
    exitStopId = exitStopId,
    exitedAtEpochMillis = exitedAtEpochMillis,
    mode = mode?.toTransitModeOrNull(),
)

private fun StoredJourneyRide.toVehicleOrNull(): JourneyRideVehicle? {
    val storedMode = mode?.toTransitModeOrNull()
    val storedRouteId = routeId
    val storedDirection = directionId
    if (storedMode == null || storedRouteId == null || storedDirection == null) return null
    return JourneyRideVehicle(
        mode = storedMode,
        routeId = storedRouteId,
        routeName = routeName.orEmpty(),
        directionId = storedDirection,
        tripId = tripId,
        serviceDate = serviceDate?.let(LocalDate::parse),
    )
}

private fun StoredJourneyStop.toDomain(): JourneyVisitedStop {
    val parentId = parentStationId
    val parentName = parentStationName
    val parentLat = parentStationLatitude
    val parentLon = parentStationLongitude
    val hasParentIdentity = parentId != null && parentName != null
    val hasParentCoords = parentLat != null && parentLon != null
    val parentPosition = if (hasParentIdentity && hasParentCoords) {
        GeoPoint(parentLat, parentLon)
    } else {
        null
    }
    return JourneyVisitedStop(
        stopId = stopId,
        stopName = stopName,
        stopPosition = GeoPoint(stopLatitude, stopLongitude),
        stopKind = stopKind.toTransitLocationKind(),
        modes = modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull),
        visitedAtEpochMillis = visitedAtEpochMillis,
        parentStationId = if (parentPosition != null) parentId else null,
        parentStationName = if (parentPosition != null) parentName else null,
        parentStationPosition = parentPosition,
    )
}
