package com.proj.hslnav.core.database.ongoing.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Where the player and the vehicles were. */
@Dao
internal abstract class OngoingJourneyLogDao {
    @Insert
    abstract suspend fun insertFixes(fixes: List<OngoingJourneyFixEntity>)

    @Insert
    abstract suspend fun insertSightings(sightings: List<OngoingJourneySightingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTrips(trips: List<OngoingJourneyTripEntity>)

    @Query("DELETE FROM ongoing_journey_sightings WHERE journeyId = :journeyId")
    abstract suspend fun deleteSightings(journeyId: String)

    @Query("DELETE FROM ongoing_journey_trips WHERE journeyId = :journeyId")
    abstract suspend fun deleteTrips(journeyId: String)

    @Transaction
    open suspend fun append(
        fixes: List<OngoingJourneyFixEntity>,
        sightings: List<OngoingJourneySightingEntity>,
        trips: List<OngoingJourneyTripEntity>,
    ) {
        insertFixes(fixes)
        insertTrips(trips)
        insertSightings(sightings)
    }

    @Transaction
    open suspend fun deleteVehicles(journeyId: String) {
        deleteSightings(journeyId)
        deleteTrips(journeyId)
    }
}
