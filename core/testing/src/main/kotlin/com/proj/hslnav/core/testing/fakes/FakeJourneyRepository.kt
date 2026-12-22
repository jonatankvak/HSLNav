package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.model.Journey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeJourneyRepository(
    initialJourneys: List<Journey> = emptyList(),
) : JourneyRepository {
    private val journeysFlow = MutableStateFlow(initialJourneys)

    var saveResultOverride: Result<Unit>? = null
    var resetResultOverride: Result<Unit>? = null

    private val _savedJourneys = mutableListOf<Journey>()
    val savedJourneys: List<Journey>
        get() = _savedJourneys.toList()

    var resetCallCount: Int = 0
        private set

    fun setJourneys(journeys: List<Journey>) {
        journeysFlow.value = journeys
    }

    override fun observeJourneys(): Flow<List<Journey>> = journeysFlow.asStateFlow()

    override suspend fun getJourneys(): List<Journey> = journeysFlow.value

    override suspend fun getJourneyById(id: String): Journey? =
        journeysFlow.value.firstOrNull { it.id == id }

    override suspend fun saveAcceptedJourney(journey: Journey): Result<Unit> {
        val override = saveResultOverride
        return when {
            override != null -> override
            journeysFlow.value.any { it.id == journey.id } ->
                Result.failure(IllegalStateException("Journey ${journey.id} already exists."))
            else -> {
                _savedJourneys += journey
                journeysFlow.update { it + journey }
                Result.success(Unit)
            }
        }
    }

    override suspend fun resetAllJourneys(): Result<Unit> {
        resetCallCount += 1
        val override = resetResultOverride
        return if (override != null) {
            override
        } else {
            journeysFlow.value = emptyList()
            Result.success(Unit)
        }
    }
}
