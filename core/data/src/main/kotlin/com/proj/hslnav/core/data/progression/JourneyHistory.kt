package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.Territory

/** Every Journey, newest first, with the XP it earned on top of the Journeys before it. */
fun deriveJourneyHistory(
    journeys: List<Journey>,
    territories: List<Territory>,
): List<JourneyHistoryEntry> {
    val orderedJourneys = journeys.sortedWith(ProgressionEngine.JourneyOrder)
    var previousXp = 0
    return orderedJourneys.mapIndexed { index, journey ->
        val xp = ProgressionEngine.derive(
            journeys = orderedJourneys.take(index + 1),
            territories = territories,
            // Mode Stop Catalogs award no XP.
            modeStopCatalogs = emptyList(),
        ).totalXp
        JourneyHistoryEntry(journey, xpEarned = xp - previousXp).also { previousXp = xp }
    }.asReversed()
}
