package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.data.catalog.ModeCatalogRepository
import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.database.DatabaseJourney
import com.proj.hslnav.core.database.DatabaseJourneyPathPoint
import com.proj.hslnav.core.database.DatabaseJourneyStop
import com.proj.hslnav.core.database.JourneyLocalDataSource
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class DefaultJourneyRepository @Inject constructor(
    private val localDataSource: JourneyLocalDataSource,
    private val territoryRepository: TerritoryRepository,
    private val modeCatalogRepository: ModeCatalogRepository,
) : JourneyRepository {
    override fun observeJourneys(): Flow<List<Journey>> =
        localDataSource.observeJourneys().map { rows -> rows.map(DatabaseJourney::toDomain) }

    override suspend fun getJourneys(): List<Journey> =
        localDataSource.getJourneys().map(DatabaseJourney::toDomain)

    override suspend fun getJourneyById(id: String): Journey? =
        localDataSource.getJourneyById(id)?.toDomain()

    override suspend fun acceptJourney(journey: Journey): Result<JourneyRewardSummary> = try {
        val priorJourneys = getJourneys()
        localDataSource.saveAcceptedJourney(journey.toDatabase())
        val territories = territoryRepository.getTerritories()
        val modeCatalogs = modeCatalogRepository.observeModeCatalogs().first()
        Result.success(
            ProgressionEngine.summarizeJourneyRewards(
                priorJourneys = priorJourneys,
                acceptedJourney = journey,
                territories = territories,
                modeCatalogs = modeCatalogs,
            ),
        )
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }

    override suspend fun resetAllProgress(): Result<Unit> = try {
        localDataSource.resetAllJourneys()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}

private fun Journey.toDatabase(): DatabaseJourney = DatabaseJourney(
    id = id,
    title = title,
    source = source.name,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    visitedStops = visitedStops.map { stop ->
        DatabaseJourneyStop(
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
        DatabaseJourneyPathPoint(
            latitude = point.position.latitude,
            longitude = point.position.longitude,
            recordedAtEpochMillis = point.recordedAtEpochMillis,
        )
    },
)

private fun DatabaseJourney.toDomain(): Journey = Journey(
    id = id,
    title = title,
    source = JourneySource.entries.firstOrNull { it.name == source } ?: JourneySource.LIVE_GPS,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    visitedStops = visitedStops.map { stop ->
        val parentId = stop.parentStationId
        val parentName = stop.parentStationName
        val parentLat = stop.parentStationLatitude
        val parentLon = stop.parentStationLongitude
        val parentPosition = if (
            parentId != null &&
            parentName != null &&
            parentLat != null &&
            parentLon != null
        ) {
            GeoPoint(parentLat, parentLon)
        } else {
            null
        }
        JourneyVisitedStop(
            stopId = stop.stopId,
            stopName = stop.stopName,
            stopPosition = GeoPoint(stop.stopLatitude, stop.stopLongitude),
            stopKind = if (stop.stopKind == TransitLocationKind.STATION.name) {
                TransitLocationKind.STATION
            } else {
                TransitLocationKind.STOP
            },
            modes = stop.modes.mapNotNullTo(linkedSetOf()) { modeName ->
                TransitMode.entries.firstOrNull { it.name == modeName }
            },
            visitedAtEpochMillis = stop.visitedAtEpochMillis,
            parentStationId = if (parentPosition != null) parentId else null,
            parentStationName = if (parentPosition != null) parentName else null,
            parentStationPosition = parentPosition,
        )
    },
    path = pathPoints.map { point ->
        JourneyPathPoint(
            position = GeoPoint(point.latitude, point.longitude),
            recordedAtEpochMillis = point.recordedAtEpochMillis,
        )
    },
)
