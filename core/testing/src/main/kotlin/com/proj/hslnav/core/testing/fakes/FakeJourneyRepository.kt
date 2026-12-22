package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.model.Journey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeJourneyRepository(
    initialJourneys: List<Journey> = emptyList(),
) : JourneyRepository {
    private val lock = Any()
    private val journeysFlow = MutableStateFlow(initialJourneys.sortedWith(JourneyOrder))

    @Volatile
    var saveFailure: Throwable? = null

    @Volatile
    var resetFailure: Throwable? = null

    private val _savedJourneys = mutableListOf<Journey>()
    val savedJourneys: List<Journey>
        get() = synchronized(lock) { _savedJourneys.toList() }

    private var _resetCallCount: Int = 0
    val resetCallCount: Int
        get() = synchronized(lock) { _resetCallCount }

    fun setJourneys(journeys: List<Journey>) {
        synchronized(lock) {
            journeysFlow.value = journeys.sortedWith(JourneyOrder)
        }
    }

    override fun observeJourneys(): Flow<List<Journey>> = journeysFlow.asStateFlow()

    override suspend fun getJourneys(): List<Journey> = journeysFlow.value

    override suspend fun getJourneyById(id: String): Journey? =
        journeysFlow.value.firstOrNull { it.id == id }

    override suspend fun saveAcceptedJourney(journey: Journey): Result<Unit> = synchronized(lock) {
        val failure = saveFailure
        val current = journeysFlow.value
        when {
            failure != null -> Result.failure(failure)
            current.any { it.id == journey.id } ->
                Result.failure(IllegalStateException("Journey ${journey.id} already exists."))
            else -> {
                _savedJourneys += journey
                journeysFlow.value = (current + journey).sortedWith(JourneyOrder)
                Result.success(Unit)
            }
        }
    }

    override suspend fun resetAllJourneys(): Result<Unit> = synchronized(lock) {
        _resetCallCount += 1
        val failure = resetFailure
        if (failure != null) {
            Result.failure(failure)
        } else {
            journeysFlow.value = emptyList()
            Result.success(Unit)
        }
    }

    private companion object {
        val JourneyOrder: Comparator<Journey> =
            compareBy(Journey::startedAtEpochMillis, Journey::finishedAtEpochMillis, Journey::id)
    }
}
