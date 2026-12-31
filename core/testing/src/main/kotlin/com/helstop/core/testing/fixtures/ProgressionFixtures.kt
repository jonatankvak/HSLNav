package com.helstop.core.testing.fixtures

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.model.Journey
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.Territory

fun samplePlayerProgression(
    journeys: List<Journey> = emptyList(),
    territories: List<Territory> = sampleHelsinkiTerritories(),
    modeStopCatalogs: List<ModeStopCatalog> = emptyList(),
): PlayerProgression = ProgressionEngine.derive(
    journeys = journeys,
    territories = territories,
    modeStopCatalogs = modeStopCatalogs,
)

fun samplePopulatedPlayerProgression(): PlayerProgression = samplePlayerProgression(
    journeys = listOf(sampleMetroJourney()),
    territories = sampleHelsinkiTerritories(),
    modeStopCatalogs = listOf(sampleModeStopCatalog()),
)
