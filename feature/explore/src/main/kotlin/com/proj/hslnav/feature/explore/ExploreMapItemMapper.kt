package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import javax.inject.Inject

/**
 * Maps nearby transit responses to canonical Explore items and map pins under station-rolled
 * discovery identity: child stops with a [NearbyTransitItem.parentStation] roll up into a single
 * canonical [TransitLocationKind.STATION] pin rather than rendering both the station and its
 * individual platforms.
 */
class ExploreMapItemMapper @Inject constructor() {

    fun rollUpNearbyItems(items: List<NearbyTransitItem>): List<NearbyTransitItem> =
        rollUpNearbyTransitItems(items)

    fun toMapItems(
        items: List<NearbyTransitItem>,
        isDiscovered: (locationId: String, index: Int) -> Boolean,
    ): List<TransitMapItem> = mapNearbyItemsToMapItems(items, isDiscovered)
}

internal fun rollUpNearbyTransitItems(items: List<NearbyTransitItem>): List<NearbyTransitItem> {
    if (items.isEmpty()) return emptyList()

    val grouped = linkedMapOf<String, MutableList<NearbyTransitItem>>()
    items.forEach { item ->
        val canonicalId = item.parentStation?.id ?: item.location.id
        grouped.getOrPut(canonicalId) { mutableListOf() }.add(item)
    }

    return grouped.entries.map { (canonicalId, group) ->
        val nearestDistance = group.minOf(NearbyTransitItem::walkingDistanceMeters)
        val directLocation = group.firstOrNull { it.location.id == canonicalId }?.location
        val parentLocation = group.firstNotNullOfOrNull(NearbyTransitItem::parentStation)
        val baseLocation = directLocation ?: requireNotNull(parentLocation)

        val mergedModes = linkedSetOf<TransitMode>()
        parentLocation?.modes?.let(mergedModes::addAll)
        group.forEach { item ->
            item.parentStation?.modes?.let(mergedModes::addAll)
            mergedModes.addAll(item.location.modes)
        }

        val canonicalKind = if (
            parentLocation != null ||
            group.any { it.location.kind == TransitLocationKind.STATION }
        ) {
            TransitLocationKind.STATION
        } else {
            baseLocation.kind
        }

        NearbyTransitItem(
            location = TransitLocation(
                id = baseLocation.id,
                name = baseLocation.name,
                position = baseLocation.position,
                kind = canonicalKind,
                modes = mergedModes,
            ),
            walkingDistanceMeters = nearestDistance,
            parentStation = null,
        )
    }.sortedWith(
        compareBy(
            NearbyTransitItem::walkingDistanceMeters,
            { it.location.name },
            { it.location.id },
        ),
    )
}

internal fun mapNearbyItemsToMapItems(
    items: List<NearbyTransitItem>,
    isDiscovered: (locationId: String, index: Int) -> Boolean,
): List<TransitMapItem> = rollUpNearbyTransitItems(items).mapIndexed { index, item ->
    TransitMapItem(
        id = item.location.id,
        name = item.location.name,
        position = item.location.position,
        kind = item.location.kind,
        modes = item.location.modes,
        discovered = isDiscovered(item.location.id, index),
    )
}
