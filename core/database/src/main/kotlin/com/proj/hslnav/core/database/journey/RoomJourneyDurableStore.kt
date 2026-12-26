package com.proj.hslnav.core.database.journey

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.internal.decodeModesCsv
import com.proj.hslnav.core.database.internal.encodeModesCsv
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyRideEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity
import com.proj.hslnav.core.database.journey.internal.JourneyWithDetails
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomJourneyDurableStore internal constructor(
    private val journeyDao: JourneyDao,
) : JourneyDurableStore {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(databaseProvider.journeyDao())

    override fun observeJourneys(): Flow<List<StoredJourney>> =
        journeyDao.observeJourneys().map { rows -> rows.map(JourneyWithDetails::toStoredJourney) }

    override suspend fun getJourneys(): List<StoredJourney> =
        journeyDao.getJourneys().map(JourneyWithDetails::toStoredJourney)

    override suspend fun getJourneyById(id: String): StoredJourney? =
        journeyDao.getJourneyById(id)?.toStoredJourney()

    override suspend fun saveAcceptedJourney(journey: StoredJourney) {
        val journeyEntity = JourneyEntity(
            id = journey.id,
            title = journey.title,
            source = journey.source,
            startedAtEpochMillis = journey.startedAtEpochMillis,
            finishedAtEpochMillis = journey.finishedAtEpochMillis,
        )
        val stopEntities = journey.visitedStops.mapIndexed { index, stop ->
            stop.toEntity(journeyId = journey.id, sequenceIndex = index)
        }
        val pathEntities = journey.pathPoints.mapIndexed { index, point ->
            JourneyPathPointEntity(
                journeyId = journey.id,
                sequenceIndex = index,
                latitude = point.latitude,
                longitude = point.longitude,
                recordedAtEpochMillis = point.recordedAtEpochMillis,
            )
        }
        journeyDao.insertJourneyWithDetails(
            journey = journeyEntity,
            stops = stopEntities,
            pathPoints = pathEntities,
            rides = journey.rides.mapIndexed { index, ride -> ride.toEntity(journey.id, sequenceIndex = index) },
        )
    }

    override suspend fun resetAllJourneys() {
        journeyDao.deleteAllJourneys()
    }
}

internal fun JourneyWithDetails.toStoredJourney(): StoredJourney = StoredJourney(
    id = journey.id,
    title = journey.title,
    source = journey.source,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    finishedAtEpochMillis = journey.finishedAtEpochMillis,
    visitedStops = visitedStops
        .sortedBy(JourneyVisitedStopEntity::sequenceIndex)
        .map(JourneyVisitedStopEntity::toStoredJourneyStop),
    pathPoints = pathPoints
        .sortedBy(JourneyPathPointEntity::sequenceIndex)
        .map { point ->
            StoredJourneyPathPoint(
                latitude = point.latitude,
                longitude = point.longitude,
                recordedAtEpochMillis = point.recordedAtEpochMillis,
            )
        },
    rides = rides.sortedBy(JourneyRideEntity::sequenceIndex).map(JourneyRideEntity::toStoredJourneyRide),
)

private fun StoredJourneyRide.toEntity(journeyId: String, sequenceIndex: Int) = JourneyRideEntity(
    journeyId = journeyId,
    sequenceIndex = sequenceIndex,
    mode = mode,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    tripId = tripId,
    serviceDate = serviceDate,
    boardingStopId = boardingStopId,
    boardedAtEpochMillis = boardedAtEpochMillis,
    exitStopId = exitStopId,
    exitedAtEpochMillis = exitedAtEpochMillis,
)

private fun JourneyRideEntity.toStoredJourneyRide() = StoredJourneyRide(
    mode = mode,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    tripId = tripId,
    serviceDate = serviceDate,
    boardingStopId = boardingStopId,
    boardedAtEpochMillis = boardedAtEpochMillis,
    exitStopId = exitStopId,
    exitedAtEpochMillis = exitedAtEpochMillis,
)

internal fun StoredJourneyStop.toEntity(
    journeyId: String,
    sequenceIndex: Int,
): JourneyVisitedStopEntity = JourneyVisitedStopEntity(
    journeyId = journeyId,
    sequenceIndex = sequenceIndex,
    stopId = stopId,
    stopName = stopName,
    stopLatitude = stopLatitude,
    stopLongitude = stopLongitude,
    stopKind = stopKind,
    modesCsv = modes.encodeModesCsv(),
    visitedAtEpochMillis = visitedAtEpochMillis,
    parentStationId = parentStationId,
    parentStationName = parentStationName,
    parentStationLatitude = parentStationLatitude,
    parentStationLongitude = parentStationLongitude,
)

internal fun JourneyVisitedStopEntity.toStoredJourneyStop(): StoredJourneyStop = StoredJourneyStop(
    stopId = stopId,
    stopName = stopName,
    stopLatitude = stopLatitude,
    stopLongitude = stopLongitude,
    stopKind = stopKind,
    modes = modesCsv.decodeModesCsv(),
    visitedAtEpochMillis = visitedAtEpochMillis,
    parentStationId = parentStationId,
    parentStationName = parentStationName,
    parentStationLatitude = parentStationLatitude,
    parentStationLongitude = parentStationLongitude,
)
