package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.model.Journey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Like the real one, it keeps **Journeys** in chronological order and saves each one only once. */
internal class InMemoryJourneyDurableStore(initialJourneys: List<Journey> = emptyList()) : JourneyDurableStore {
    private val journeys = MutableStateFlow(initialJourneys.sortedWith(Journey.ChronologicalOrder))
    val savedJourneys: List<Journey> get() = journeys.value

    var saveFailure: Exception? = null
    var resetFailure: Exception? = null

    override fun observeJourneys(): Flow<List<Journey>> = journeys

    override suspend fun getJourneys(): List<Journey> = journeys.value

    override suspend fun getJourneyById(id: String): Journey? = journeys.value.find { it.id == id }

    override suspend fun saveAcceptedJourney(journey: Journey) {
        saveFailure?.let { throw it }
        check(getJourneyById(journey.id) == null) { "Journey ${journey.id} is already saved." }
        journeys.value = (journeys.value + journey).sortedWith(Journey.ChronologicalOrder)
    }

    override suspend fun resetAllJourneys() {
        resetFailure?.let { throw it }
        journeys.value = emptyList()
    }
}
