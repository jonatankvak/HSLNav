package com.proj.hslnav.core.database.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface JourneyDao {
    @Transaction
    @Query("SELECT * FROM journeys ORDER BY startedAtEpochMillis ASC, finishedAtEpochMillis ASC, id ASC")
    fun observeJourneys(): Flow<List<JourneyWithDetails>>

    @Transaction
    @Query("SELECT * FROM journeys ORDER BY startedAtEpochMillis ASC, finishedAtEpochMillis ASC, id ASC")
    suspend fun getJourneys(): List<JourneyWithDetails>

    @Transaction
    @Query("SELECT * FROM journeys WHERE id = :id")
    suspend fun getJourneyById(id: String): JourneyWithDetails?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJourney(journey: JourneyEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVisitedStops(stops: List<JourneyVisitedStopEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPathPoints(points: List<JourneyPathPointEntity>)

    @Transaction
    suspend fun insertJourneyWithDetails(
        journey: JourneyEntity,
        stops: List<JourneyVisitedStopEntity>,
        pathPoints: List<JourneyPathPointEntity>,
    ) {
        insertJourney(journey)
        if (stops.isNotEmpty()) insertVisitedStops(stops)
        if (pathPoints.isNotEmpty()) insertPathPoints(pathPoints)
    }

    @Query("DELETE FROM journeys")
    suspend fun deleteAllJourneys()
}

@Dao
internal interface ModeCatalogDao {
    @Query("SELECT * FROM mode_catalog_locations ORDER BY catalogMode ASC, name ASC, locationId ASC")
    fun observeAllCatalogLocations(): Flow<List<ModeCatalogLocationEntity>>

    @Query("SELECT * FROM mode_catalog_locations WHERE catalogMode = :catalogMode ORDER BY name ASC, locationId ASC")
    suspend fun getCatalogLocations(catalogMode: String): List<ModeCatalogLocationEntity>

    @Query("DELETE FROM mode_catalog_locations WHERE catalogMode = :catalogMode")
    suspend fun deleteCatalogLocations(catalogMode: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCatalogLocations(entries: List<ModeCatalogLocationEntity>)

    @Transaction
    suspend fun replaceCatalog(
        catalogMode: String,
        entries: List<ModeCatalogLocationEntity>,
    ) {
        deleteCatalogLocations(catalogMode)
        if (entries.isNotEmpty()) {
            insertCatalogLocations(entries)
        }
    }
}
