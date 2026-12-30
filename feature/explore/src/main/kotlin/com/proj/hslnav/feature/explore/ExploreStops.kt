package com.proj.hslnav.feature.explore

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.maps.TransitMapItem
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.VehicleTripStop

/** A nearby **Transit Location**, and whether the player has its **Discovery**. */
@Immutable
data class ExploreStop(
    val item: NearbyTransitItem,
    val discovered: Boolean,
)

/**
 * The only place that decides the **Discovery** status Explore shows. The Nearby sheet, the selected stop and the map
 * all read it.
 *
 * @param visibleItems the nearby **Transit Locations** after **Station Grouping** and mode filtering.
 * @param discoveredLocationIds see [toDiscoveredLocationIds].
 * @param passedStops the stops of the **Ongoing Journey**. The map lights them up before they become **Discoveries**.
 */
@Immutable
data class ExploreStops(
    private val visibleItems: List<NearbyTransitItem> = emptyList(),
    private val discoveredLocationIds: Set<String> = emptySet(),
    private val passedStops: List<VehicleTripStop> = emptyList(),
) {
    val nearby: List<ExploreStop> = visibleItems.map { item ->
        ExploreStop(item, discovered = item.location.id in discoveredLocationIds)
    }

    val mapItems: List<TransitMapItem> = buildMapItems()

    /** Returns this same instance when nothing changed, so Compose can skip the list and the map. */
    internal fun updated(
        visibleItems: List<NearbyTransitItem>,
        discoveredLocationIds: Set<String>,
        passedStops: List<VehicleTripStop>,
    ): ExploreStops {
        val isUnchanged = this.visibleItems == visibleItems &&
            this.discoveredLocationIds == discoveredLocationIds &&
            this.passedStops == passedStops
        return if (isUnchanged) this else ExploreStops(visibleItems, discoveredLocationIds, passedStops)
    }

    private fun buildMapItems(): List<TransitMapItem> {
        if (passedStops.isEmpty()) {
            return nearby.map { it.item.location.toMapItem(discovered = it.discovered, newlyDiscovered = false) }
        }
        val passedIds = passedStops.mapTo(hashSetOf(), VehicleTripStop::transitLocationId)
        val nearbyIds = nearby.mapTo(hashSetOf()) { it.item.location.id }
        val nearbyItems = nearby.map { stop ->
            val isPassed = stop.item.location.id in passedIds
            stop.item.location.toMapItem(discovered = stop.discovered || isPassed, newlyDiscovered = isPassed)
        }
        val passedElsewhere = passedStops
            .filterNot { it.transitLocationId in nearbyIds }
            .map { (it.parentStation ?: it.location).toMapItem(discovered = true, newlyDiscovered = true) }
        return nearbyItems + passedElsewhere
    }
}

/** Includes the exact **Stops** visited, for nearby data that does not know their parent **Station**. */
internal fun PlayerProgression.toDiscoveredLocationIds(): Set<String> = buildSet {
    discoveries.forEach { (locationId, discovered) ->
        add(locationId)
        addAll(discovered.exactStopIds)
    }
}

private fun TransitLocation.toMapItem(discovered: Boolean, newlyDiscovered: Boolean) = TransitMapItem(
    id = id,
    name = name,
    position = position,
    kind = kind,
    modes = modes,
    discovered = discovered,
    newlyDiscovered = newlyDiscovered,
)
