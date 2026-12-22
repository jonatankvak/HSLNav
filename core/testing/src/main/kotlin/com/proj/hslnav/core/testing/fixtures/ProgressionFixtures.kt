package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.Territory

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
    journeys = listOf(sampleSimulatedMetroJourney()),
    territories = sampleHelsinkiTerritories(),
    modeStopCatalogs = listOf(sampleModeStopCatalog()),
)
