package com.proj.hslnav.core.database.ongoing.internal

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
internal abstract class OngoingJourneyDao {
    @Query("SELECT * FROM ongoing_journeys LIMIT 1")
    abstract suspend fun getJourney(): OngoingJourneyEntity?

    @Query("SELECT * FROM ongoing_journey_offline_periods WHERE journeyId = :journeyId ORDER BY rowId")
    abstract suspend fun getOfflinePeriods(journeyId: String): List<OngoingJourneyOfflinePeriodEntity>

    @Query("SELECT * FROM ongoing_journey_answers WHERE journeyId = :journeyId ORDER BY rowId")
    abstract suspend fun getAnswers(journeyId: String): List<OngoingJourneyAnswerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertJourney(journey: OngoingJourneyEntity)

    @Query(
        "UPDATE ongoing_journeys SET finishedAtEpochMillis = :finishedAtEpochMillis, outcome = :outcome " +
            "WHERE id = :id",
    )
    abstract suspend fun updateJourney(id: String, finishedAtEpochMillis: Long?, outcome: String?)

    @Insert
    abstract suspend fun insertOfflinePeriods(periods: List<OngoingJourneyOfflinePeriodEntity>)

    @Insert
    abstract suspend fun insertAnswer(answer: OngoingJourneyAnswerEntity)

    /** There is never more than one. Everything that belongs to it is deleted too. */
    @Query("DELETE FROM ongoing_journeys")
    abstract suspend fun deleteJourney()

    @Query("DELETE FROM ongoing_journey_offline_periods WHERE journeyId = :journeyId")
    abstract suspend fun deleteOfflinePeriods(journeyId: String)

    @Transaction
    open suspend fun replaceJourney(journey: OngoingJourneyEntity) {
        deleteJourney()
        insertJourney(journey)
    }

    @Transaction
    open suspend fun replaceOfflinePeriods(journeyId: String, periods: List<OngoingJourneyOfflinePeriodEntity>) {
        deleteOfflinePeriods(journeyId)
        insertOfflinePeriods(periods)
    }
}
