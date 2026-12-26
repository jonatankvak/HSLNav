package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.Territory

/** Every Journey, newest first, with the XP it earned on top of the Journeys before it. */
fun deriveJourneyHistory(
    journeys: List<Journey>,
    territories: List<Territory>,
): List<JourneyHistoryEntry> = ProgressionEngine.deriveHistory(journeys, territories)
