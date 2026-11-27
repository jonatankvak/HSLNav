package com.proj.hslnav.core.maps

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocationKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Polygon
import org.maplibre.spatialk.geojson.Position

internal const val PropertyId = "id"
internal const val PropertyName = "name"
internal const val PropertyKind = "kind"
internal const val PropertyDiscovered = "discovered"
internal const val PropertyNewlyDiscovered = "newlyDiscovered"
internal const val PropertyStatus = "status"
internal const val PropertyIsActive = "isActive"

internal data class TransitMapItemBuckets(
    val undiscovered: FeatureCollection<Point, JsonObject>,
    val discoveredStops: FeatureCollection<Point, JsonObject>,
    val discoveredStations: FeatureCollection<Point, JsonObject>,
    val newlyDiscoveredStops: FeatureCollection<Point, JsonObject>,
    val newlyDiscoveredStations: FeatureCollection<Point, JsonObject>,
)

internal data class TerritoryOverlayBuckets(
    val unclaimed: FeatureCollection<Polygon, JsonObject>,
    val inProgress: FeatureCollection<Polygon, JsonObject>,
    val claimed: FeatureCollection<Polygon, JsonObject>,
)

internal fun GeoPoint.toPosition(): Position = Position(longitude = longitude, latitude = latitude)

internal fun List<TransitMapItem>.partitionToFeatureCollections(): TransitMapItemBuckets {
    val undiscovered = mutableListOf<Feature<Point, JsonObject>>()
    val discoveredStops = mutableListOf<Feature<Point, JsonObject>>()
    val discoveredStations = mutableListOf<Feature<Point, JsonObject>>()
    val newlyDiscoveredStops = mutableListOf<Feature<Point, JsonObject>>()
    val newlyDiscoveredStations = mutableListOf<Feature<Point, JsonObject>>()

    forEach { item ->
        val feature = item.toFeature()
        if (!item.discovered) {
            undiscovered += feature
        } else {
            when (item.kind) {
                TransitLocationKind.STOP -> {
                    discoveredStops += feature
                    if (item.newlyDiscovered) newlyDiscoveredStops += feature
                }

                TransitLocationKind.STATION -> {
                    discoveredStations += feature
                    if (item.newlyDiscovered) newlyDiscoveredStations += feature
                }
            }
        }
    }

    return TransitMapItemBuckets(
        undiscovered = FeatureCollection(undiscovered),
        discoveredStops = FeatureCollection(discoveredStops),
        discoveredStations = FeatureCollection(discoveredStations),
        newlyDiscoveredStops = FeatureCollection(newlyDiscoveredStops),
        newlyDiscoveredStations = FeatureCollection(newlyDiscoveredStations),
    )
}

internal fun List<TerritoryOverlay>.partitionToFeatureCollections(): TerritoryOverlayBuckets {
    val unclaimed = mutableListOf<Feature<Polygon, JsonObject>>()
    val inProgress = mutableListOf<Feature<Polygon, JsonObject>>()
    val claimed = mutableListOf<Feature<Polygon, JsonObject>>()

    forEach { territory ->
        val feature = territory.toFeatureOrNull() ?: return@forEach
        when (territory.status) {
            TerritoryOverlayStatus.UNCLAIMED -> unclaimed += feature
            TerritoryOverlayStatus.IN_PROGRESS -> inProgress += feature
            TerritoryOverlayStatus.CLAIMED -> claimed += feature
        }
    }

    return TerritoryOverlayBuckets(
        unclaimed = FeatureCollection(unclaimed),
        inProgress = FeatureCollection(inProgress),
        claimed = FeatureCollection(claimed),
    )
}

internal fun List<JourneyTrail>.toTrailFeatureCollection(): FeatureCollection<LineString, JsonObject> {
    val features = mapNotNull { trail ->
        if (trail.points.size < 2) return@mapNotNull null
        Feature(
            geometry = LineString(trail.points.map(GeoPoint::toPosition)),
            properties = buildJsonObject {
                put(PropertyId, trail.id)
                put(PropertyIsActive, trail.isActive)
            },
            id = JsonPrimitive(trail.id),
        )
    }
    return FeatureCollection(features)
}

internal fun GeoPoint?.toUserFeatureCollection(): FeatureCollection<Point, JsonObject> {
    val position = this ?: return FeatureCollection(emptyList())
    return FeatureCollection(
        listOf(
            Feature(
                geometry = Point(position.toPosition()),
                properties = JsonObject(emptyMap()),
            ),
        ),
    )
}

private fun TransitMapItem.toFeature(): Feature<Point, JsonObject> = Feature(
    geometry = Point(position.toPosition()),
    properties = buildJsonObject {
        put(PropertyId, id)
        put(PropertyName, name)
        put(PropertyKind, kind.name)
        put(PropertyDiscovered, discovered)
        put(PropertyNewlyDiscovered, newlyDiscovered)
    },
    id = JsonPrimitive(id),
)

private fun TerritoryOverlay.toFeatureOrNull(): Feature<Polygon, JsonObject>? {
    val normalizedRings = rings.mapNotNull { ring ->
        if (ring.size < 3) return@mapNotNull null
        val closed = if (ring.first() == ring.last()) ring else ring + ring.first()
        if (closed.size < 4) return@mapNotNull null
        closed.map(GeoPoint::toPosition)
    }
    if (normalizedRings.isEmpty()) return null
    return Feature(
        geometry = Polygon(normalizedRings),
        properties = buildJsonObject {
            put(PropertyId, id)
            put(PropertyName, name)
            put(PropertyStatus, status.name)
        },
        id = JsonPrimitive(id),
    )
}
