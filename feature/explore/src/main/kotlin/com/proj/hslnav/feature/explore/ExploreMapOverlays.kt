package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryProgress

internal fun OngoingJourney?.toActiveJourneyTrail(): JourneyTrail? =
    this?.takeIf { it.path.size >= 2 }?.let { journey ->
        JourneyTrail(
            id = "ongoing-${journey.id}",
            points = journey.path.map(JourneyPathPoint::position),
        )
    }

internal fun TerritoryProgress.toExploreTerritoryOverlay(): TerritoryOverlay = TerritoryOverlay(
    id = territory.id,
    name = territory.name,
    rings = territory.polygons.map { it.exteriorRing },
    status = when {
        isClaimed -> TerritoryOverlayStatus.CLAIMED
        discoveredCount > 0 -> TerritoryOverlayStatus.IN_PROGRESS
        else -> TerritoryOverlayStatus.UNCLAIMED
    },
)

internal fun Territory.toUnclaimedTerritoryOverlay(): TerritoryOverlay = TerritoryOverlay(
    id = id,
    name = name,
    rings = polygons.map { it.exteriorRing },
    status = TerritoryOverlayStatus.UNCLAIMED,
)
