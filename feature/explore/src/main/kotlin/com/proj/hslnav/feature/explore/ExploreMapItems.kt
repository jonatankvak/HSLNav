package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.maps.JourneyTrail
import com.proj.hslnav.core.maps.TerritoryOverlay
import com.proj.hslnav.core.maps.TerritoryOverlayStatus
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryProgress
import com.proj.hslnav.core.model.groupNearbyByStation

internal fun List<NearbyTransitItem>.toExploreMapItems(
    discoveredLocationIds: Set<String>,
): List<TransitMapItem> = groupNearbyByStation().toGroupedExploreMapItems(discoveredLocationIds)

internal fun List<NearbyTransitItem>.toGroupedExploreMapItems(
    discoveredLocationIds: Set<String>,
): List<TransitMapItem> = map { item ->
    TransitMapItem(
        id = item.location.id,
        name = item.location.name,
        position = item.location.position,
        kind = item.location.kind,
        modes = item.location.modes,
        discovered = item.location.id in discoveredLocationIds,
    )
}

internal fun List<Journey>.toExploreJourneyTrails(): List<JourneyTrail> = mapNotNull { journey ->
    if (journey.path.size < 2) {
        null
    } else {
        JourneyTrail(
            id = journey.id,
            points = journey.path.map(JourneyPathPoint::position),
            isActive = false,
        )
    }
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
