package com.proj.hslnav.core.maps

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.model.GroupedTransitLocation
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.groupByStation

/**
 * What [JourneyMap] and [JourneyPathMap] draw of one **Journey**.
 *
 * @property locations each visited **Transit Location** once, in the order of the first visits.
 */
@Immutable
data class JourneyMapData(
    val trail: JourneyTrail,
    val locations: List<TransitMapItem>,
) {
    /** The area around the trail and the locations. The recorded path does not always reach every location. */
    internal fun bounds(minSpanDegrees: Double): GeoBounds? =
        (trail.points + locations.map(TransitMapItem::position)).toBounds(minSpanDegrees)

    /** Says places, because the lists beside the maps count every visit to a **Stop**. */
    internal val locationCountText: String
        get() = if (locations.size == 1) "1 place" else "${locations.size} places"
}

/**
 * Applies **Station Grouping** to the visited **Stops**, so a **Station** is drawn once, at its own
 * position, however many of its platforms were visited and however often.
 */
fun Journey.toMapData(newlyDiscoveredIds: Set<String> = emptySet()) = JourneyMapData(
    trail = JourneyTrail(id = id, points = path.map(JourneyPathPoint::position)),
    locations = visitedStops
        .groupByStation(
            locationOf = JourneyVisitedStop::toStopLocation,
            parentStationOf = JourneyVisitedStop::parentStationLocationOrNull,
        )
        .map(GroupedTransitLocation<JourneyVisitedStop>::location)
        .map { location ->
            TransitMapItem(
                id = location.id,
                name = location.name,
                position = location.position,
                kind = location.kind,
                modes = location.modes,
                discovered = true,
                newlyDiscovered = location.id in newlyDiscoveredIds,
            )
        },
)
