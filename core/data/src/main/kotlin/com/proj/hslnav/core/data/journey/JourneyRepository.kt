package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import kotlinx.coroutines.flow.Flow

interface JourneyRepository {
    fun observeJourneys(): Flow<List<Journey>>

    suspend fun getJourneys(): List<Journey>

    suspend fun getJourneyById(id: String): Journey?

    suspend fun acceptJourney(journey: Journey): Result<JourneyRewardSummary>

    suspend fun resetAllProgress(): Result<Unit>
}
