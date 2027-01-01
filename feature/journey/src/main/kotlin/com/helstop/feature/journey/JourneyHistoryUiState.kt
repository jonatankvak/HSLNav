package com.helstop.feature.journey

import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyVisitedStop

sealed interface JourneyHistoryUiState {
    data object Loading : JourneyHistoryUiState

    data object Error : JourneyHistoryUiState

    /** @property journeys newest first. */
    data class Content(val journeys: List<JourneyHistoryItem>) : JourneyHistoryUiState
}

/**
 * @property rides empty for **Journeys** accepted before rides were saved.
 * @property stopCount every **Transit Location** once, however often it was visited.
 * @property foundText null when the journey found nothing.
 */
data class JourneyHistoryItem(
    val id: String,
    val title: String,
    val startedAtEpochMillis: Long,
    val rides: List<JourneyRideLabel>,
    val stopCount: Int,
    val foundText: String?,
    val xpEarned: Int,
)

internal fun JourneyHistoryEntry.toHistoryItem() = JourneyHistoryItem(
    id = journey.id,
    title = journey.title,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    rides = journey.rides.map { it.toLabel() },
    stopCount = journey.visitedStops.distinctBy(JourneyVisitedStop::transitLocationId).size,
    foundText = rewards.foundText(),
    xpEarned = xpEarned,
)
