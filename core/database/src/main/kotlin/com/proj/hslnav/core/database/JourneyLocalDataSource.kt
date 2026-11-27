package com.proj.hslnav.core.database

import kotlinx.coroutines.flow.Flow

interface JourneyLocalDataSource {
    fun observeJourneys(): Flow<List<DatabaseJourney>>

    suspend fun getJourneys(): List<DatabaseJourney>

    suspend fun getJourneyById(id: String): DatabaseJourney?

    suspend fun saveAcceptedJourney(journey: DatabaseJourney)

    suspend fun resetAllJourneys()
}
