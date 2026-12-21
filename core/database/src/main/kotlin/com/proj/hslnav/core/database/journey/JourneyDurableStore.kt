package com.proj.hslnav.core.database.journey

import kotlinx.coroutines.flow.Flow

interface JourneyDurableStore {
    fun observeJourneys(): Flow<List<StoredJourney>>

    suspend fun getJourneys(): List<StoredJourney>

    suspend fun getJourneyById(id: String): StoredJourney?

    suspend fun saveAcceptedJourney(journey: StoredJourney)

    suspend fun resetAllJourneys()
}
