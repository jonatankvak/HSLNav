package com.proj.hslnav.core.database

import com.proj.hslnav.core.database.internal.JourneyDao
import com.proj.hslnav.core.database.internal.JourneyEntity
import com.proj.hslnav.core.database.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.internal.JourneyVisitedStopEntity
import com.proj.hslnav.core.database.internal.JourneyWithDetails
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomJourneyLocalDataSource internal constructor(
    private val journeyDao: JourneyDao,
) : JourneyLocalDataSource {
    @Inject
    constructor(localDatabase: HslNavLocalDatabase) : this(localDatabase.journeyDao())

    override fun observeJourneys(): Flow<List<DatabaseJourney>> =
        journeyDao.observeJourneys().map { rows -> rows.map(JourneyWithDetails::toDatabaseJourney) }

    override suspend fun getJourneys(): List<DatabaseJourney> =
        journeyDao.getJourneys().map(JourneyWithDetails::toDatabaseJourney)

    override suspend fun getJourneyById(id: String): DatabaseJourney? =
        journeyDao.getJourneyById(id)?.toDatabaseJourney()

    override suspend fun saveAcceptedJourney(journey: DatabaseJourney) {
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
        )
    }

    override suspend fun resetAllJourneys() {
        journeyDao.deleteAllJourneys()
    }
}

internal fun JourneyWithDetails.toDatabaseJourney(): DatabaseJourney = DatabaseJourney(
    id = journey.id,
    title = journey.title,
    source = journey.source,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    finishedAtEpochMillis = journey.finishedAtEpochMillis,
    visitedStops = visitedStops
        .sortedBy(JourneyVisitedStopEntity::sequenceIndex)
        .map(JourneyVisitedStopEntity::toDatabaseJourneyStop),
    pathPoints = pathPoints
        .sortedBy(JourneyPathPointEntity::sequenceIndex)
        .map { point ->
            DatabaseJourneyPathPoint(
                latitude = point.latitude,
                longitude = point.longitude,
                recordedAtEpochMillis = point.recordedAtEpochMillis,
            )
        },
)

internal fun DatabaseJourneyStop.toEntity(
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

internal fun JourneyVisitedStopEntity.toDatabaseJourneyStop(): DatabaseJourneyStop = DatabaseJourneyStop(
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

internal fun Set<String>.encodeModesCsv(): String =
    asSequence()
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinct()
        .sorted()
        .joinToString(",")

internal fun String.decodeModesCsv(): Set<String> =
    split(',')
        .asSequence()
        .map(String::trim)
        .filter(String::isNotBlank)
        .toCollection(linkedSetOf())
