package com.helstop.core.maps

import androidx.compose.runtime.Immutable
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.GroupedTransitLocation
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.groupByStation

/**
 * What [JourneyMap] and [JourneyPathMap] draw of one **Journey**.
 *
 * @property sections the [trail] cut into its rides and the parts between them, each with its own mode.
 * @property locations each visited **Transit Location** once, in the order of the first visits.
 */
@Immutable
data class JourneyMapData(
    val trail: JourneyTrail,
    val sections: List<JourneyTrail>,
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
    sections = trailSections(),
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

/**
 * Each step between two recorded points belongs to the **Ride** that was going on halfway through it.
 * Steps in a row with the same **Ride**, or with none, make one section.
 */
private fun Journey.trailSections(): List<JourneyTrail> {
    class Section(val ride: JourneyRide?, val points: MutableList<GeoPoint>)

    val sections = mutableListOf<Section>()
    path.zipWithNext { from, to ->
        val halfway = from.recordedAtEpochMillis + (to.recordedAtEpochMillis - from.recordedAtEpochMillis) / 2
        val ride = rides.find { halfway in it.boardedAtEpochMillis..it.exitedAtEpochMillis }
        val current = sections.lastOrNull()
        if (current != null && current.ride == ride) {
            current.points += to.position
        } else {
            sections += Section(ride, mutableListOf(from.position, to.position))
        }
    }
    return sections.mapIndexed { index, section ->
        JourneyTrail(id = "$id-$index", points = section.points, mode = section.ride?.mode)
    }
}
