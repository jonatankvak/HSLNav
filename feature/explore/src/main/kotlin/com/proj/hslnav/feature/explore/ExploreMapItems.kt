package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.groupNearbyByStation

internal fun List<NearbyTransitItem>.toExploreMapItems(
    isDiscovered: (locationId: String, index: Int) -> Boolean,
): List<TransitMapItem> = groupNearbyByStation().mapIndexed { index, item ->
    TransitMapItem(
        id = item.location.id,
        name = item.location.name,
        position = item.location.position,
        kind = item.location.kind,
        modes = item.location.modes,
        discovered = isDiscovered(item.location.id, index),
    )
}
