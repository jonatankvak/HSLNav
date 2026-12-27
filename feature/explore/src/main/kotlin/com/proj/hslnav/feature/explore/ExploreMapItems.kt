package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.passedStops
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
    ongoingJourney: OngoingJourney? = null,
): List<TransitMapItem> {
    val passedStops = ongoingJourney?.passedStops().orEmpty()
    val passedIds = passedStops.mapTo(hashSetOf()) { stop -> stop.parentStation?.id ?: stop.location.id }
    val baseItems = map { item ->
        val isPassed = item.location.id in passedIds
        val wasDiscovered = item.location.id in discoveredLocationIds
        TransitMapItem(
            id = item.location.id,
            name = item.location.name,
            position = item.location.position,
            kind = item.location.kind,
            modes = item.location.modes,
            discovered = wasDiscovered || isPassed,
            newlyDiscovered = isPassed,
        )
    }
    if (passedStops.isEmpty()) return baseItems
    val existingIds = baseItems.mapTo(hashSetOf(), TransitMapItem::id)
    val extraPassedItems = passedStops.mapNotNull { tripStop ->
        val location = tripStop.parentStation ?: tripStop.location
        if (location.id in existingIds) {
            null
        } else {
            TransitMapItem(
                id = location.id,
                name = location.name,
                position = location.position,
                kind = location.kind,
                modes = location.modes,
                discovered = true,
                newlyDiscovered = true,
            )
        }
    }
    return baseItems + extraPassedItems
}

internal fun OngoingJourney?.toActiveJourneyTrail(): JourneyTrail? =
    this?.takeIf { it.path.size >= 2 }?.let { journey ->
        JourneyTrail(
            id = "ongoing-${journey.id}",
            points = journey.path.map(JourneyPathPoint::position),
            isActive = true,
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
