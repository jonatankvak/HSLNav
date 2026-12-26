package com.proj.hslnav.core.database.journey.internal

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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRides(rides: List<JourneyRideEntity>)

    @Transaction
    suspend fun insertJourneyWithDetails(
        journey: JourneyEntity,
        stops: List<JourneyVisitedStopEntity>,
        pathPoints: List<JourneyPathPointEntity>,
        rides: List<JourneyRideEntity> = emptyList(),
    ) {
        insertJourney(journey)
        if (stops.isNotEmpty()) insertVisitedStops(stops)
        if (pathPoints.isNotEmpty()) insertPathPoints(pathPoints)
        if (rides.isNotEmpty()) insertRides(rides)
    }

    @Query("DELETE FROM journeys")
    suspend fun deleteAllJourneys()
}
