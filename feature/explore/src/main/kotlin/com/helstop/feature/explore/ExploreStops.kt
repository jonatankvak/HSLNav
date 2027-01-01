package com.helstop.feature.explore

import androidx.compose.runtime.Immutable
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.maps.TransitMapItem
import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.VehicleTripStop

/** A nearby **Transit Location**, and since when the player has its **Discovery**. */
@Immutable
data class ExploreStop(
    val item: NearbyTransitItem,
    val discoveredAtEpochMillis: Long? = null,
) {
    val discovered: Boolean get() = discoveredAtEpochMillis != null

    val distanceText: String get() = "${item.walkingDistanceMeters} m"

    val modesText: String
        get() = item.location.modes.joinToString(" · ") { it.compactLabel }.ifEmpty {
            when (item.location.kind) {
                TransitLocationKind.STATION -> "Station"
                TransitLocationKind.STOP -> "Stop"
            }
        }
}

/**
 * The only place that decides the **Discovery** status Explore shows. The **Explore Panel** and the map both read
 * it.
 *
 * @param visibleItems the nearby **Transit Locations** after **Station Grouping** and mode filtering.
 * @param discoveryTimes see [toDiscoveryTimes].
 * @param passedStops the stops of the **Ongoing Journey**. The map lights them up before they become **Discoveries**.
 */
@Immutable
data class ExploreStops(
    private val visibleItems: List<NearbyTransitItem> = emptyList(),
    private val discoveryTimes: Map<String, Long> = emptyMap(),
    private val passedStops: List<VehicleTripStop> = emptyList(),
) {
    val nearby: List<ExploreStop> = visibleItems.map { item ->
        ExploreStop(item, discoveredAtEpochMillis = discoveryTimes[item.location.id])
    }

    val mapItems: List<TransitMapItem> = buildMapItems()

    /** Returns this same instance when nothing changed, so Compose can skip the list and the map. */
    internal fun updated(
        visibleItems: List<NearbyTransitItem>,
        discoveryTimes: Map<String, Long>,
        passedStops: List<VehicleTripStop>,
    ): ExploreStops {
        val isUnchanged = this.visibleItems == visibleItems &&
            this.discoveryTimes == discoveryTimes &&
            this.passedStops == passedStops
        return if (isUnchanged) this else ExploreStops(visibleItems, discoveryTimes, passedStops)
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

/**
 * When each **Transit Location** was discovered, by its id. Includes the exact **Stops** visited, for nearby data that
 * does not know their parent **Station**.
 */
internal fun PlayerProgression.toDiscoveryTimes(): Map<String, Long> = buildMap {
    discoveries.forEach { (locationId, discovered) ->
        discovered.exactStopIds.forEach { stopId -> put(stopId, discovered.firstDiscoveredAtEpochMillis) }
        put(locationId, discovered.firstDiscoveredAtEpochMillis)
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
