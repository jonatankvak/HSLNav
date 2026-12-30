package com.proj.hslnav.core.database.journey

import com.proj.hslnav.core.model.Journey
import kotlinx.coroutines.flow.Flow

/** **Durable Store** of accepted **Journeys**, in the order of [Journey.ChronologicalOrder]. */
interface JourneyDurableStore {
    fun observeJourneys(): Flow<List<Journey>>

    suspend fun getJourneys(): List<Journey>

    suspend fun getJourneyById(id: String): Journey?

    suspend fun saveAcceptedJourney(journey: Journey)

    suspend fun resetAllJourneys()
}
