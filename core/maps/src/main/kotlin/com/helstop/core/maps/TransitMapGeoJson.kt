package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.dominantTransitMode
import kotlin.math.cos
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Polygon
import org.maplibre.spatialk.geojson.Position

internal const val PropertyId = "id"
internal const val PropertyName = "name"
internal const val PropertyKind = "kind"
internal const val PropertyPrimaryMode = "primaryMode"
internal const val PropertyDiscovered = "discovered"
internal const val PropertyNewlyDiscovered = "newlyDiscovered"
internal const val PropertyStatus = "status"

private const val MaxNearbyGlintPins = 4

internal data class TransitMapItemBuckets(
    val undiscovered: FeatureCollection<Point, JsonObject>,
    val undiscoveredNearbyGlint: FeatureCollection<Point, JsonObject>,
    val discoveredStops: FeatureCollection<Point, JsonObject>,
    val discoveredStations: FeatureCollection<Point, JsonObject>,
)

internal data class TerritoryOverlayBuckets(
    val unclaimed: FeatureCollection<Polygon, JsonObject>,
    val inProgress: FeatureCollection<Polygon, JsonObject>,
    val claimed: FeatureCollection<Polygon, JsonObject>,
)

internal fun GeoPoint.toPosition(): Position = Position(longitude = longitude, latitude = latitude)

/**
 * Selects the feature ID nearest to [tapPosition] across queried stop/station layers, falling back
 * to the front-most feature if [tapPosition] is unavailable or features lack point geometry.
 */
internal fun pickNearestFeatureId(
    features: List<Feature<Geometry, JsonObject?>>,
    tapPosition: Position?,
): String? {
    val withIds = features.mapNotNull { feature ->
        val id = feature.properties?.get(PropertyId)?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        feature to id
    }
    return when {
        withIds.isEmpty() -> null
        tapPosition == null -> withIds.first().second
        else -> {
            val longitudeScale = cos(Math.toRadians(tapPosition.latitude))
            withIds.minByOrNull { (feature, _) ->
                val point = feature.geometry as? Point ?: return@minByOrNull Double.POSITIVE_INFINITY
                val dLat = point.coordinates.latitude - tapPosition.latitude
                val dLon = (point.coordinates.longitude - tapPosition.longitude) * longitudeScale
                dLat * dLat + dLon * dLon
            }?.second
        }
    }
}

internal fun List<TransitMapItem>.partitionToFeatureCollections(): TransitMapItemBuckets {
    val undiscovered = mutableListOf<Feature<Point, JsonObject>>()
    val undiscoveredGlint = mutableListOf<Feature<Point, JsonObject>>()
    val discoveredStops = mutableListOf<Feature<Point, JsonObject>>()
    val discoveredStations = mutableListOf<Feature<Point, JsonObject>>()

    forEach { item ->
        val primaryMode = item.modes.dominantTransitMode()
        val feature = item.toFeature(primaryMode)
        if (!item.discovered) {
            undiscovered += feature
            if (undiscoveredGlint.size < MaxNearbyGlintPins) {
                undiscoveredGlint += feature
            }
        } else {
            when (item.kind) {
                TransitLocationKind.STOP -> discoveredStops += feature
                TransitLocationKind.STATION -> discoveredStations += feature
            }
        }
    }

    return TransitMapItemBuckets(
        undiscovered = FeatureCollection(undiscovered),
        undiscoveredNearbyGlint = FeatureCollection(undiscoveredGlint),
        discoveredStops = FeatureCollection(discoveredStops),
        discoveredStations = FeatureCollection(discoveredStations),
    )
}

/** All of them in one collection, for a map that draws every **Transit Location** in the same way. */
internal fun List<TransitMapItem>.toLocationFeatureCollection(): FeatureCollection<Point, JsonObject> =
    FeatureCollection(map { it.toFeature(it.modes.dominantTransitMode()) })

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
                trail.mode?.let { put(PropertyPrimaryMode, it.name) }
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

private fun TransitMapItem.toFeature(primaryMode: TransitMode): Feature<Point, JsonObject> = Feature(
    geometry = Point(position.toPosition()),
    properties = buildJsonObject {
        put(PropertyId, id)
        put(PropertyName, name)
        put(PropertyKind, kind.name)
        put(PropertyPrimaryMode, primaryMode.name)
        put(PropertyDiscovered, discovered)
        put(PropertyNewlyDiscovered, discovered && newlyDiscovered)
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
