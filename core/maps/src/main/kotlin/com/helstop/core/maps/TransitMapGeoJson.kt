package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.dominantTransitMode
import kotlin.math.cos
import kotlin.math.hypot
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
    val highlighted: FeatureCollection<Polygon, JsonObject>,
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
    val highlighted = mutableListOf<Feature<Polygon, JsonObject>>()

    forEach { territory ->
        val feature = territory.toFeatureOrNull() ?: return@forEach
        when (territory.status) {
            TerritoryOverlayStatus.UNCLAIMED -> unclaimed += feature
            TerritoryOverlayStatus.IN_PROGRESS -> inProgress += feature
            TerritoryOverlayStatus.CLAIMED -> claimed += feature
            TerritoryOverlayStatus.HIGHLIGHTED -> highlighted += feature
        }
    }

    return TerritoryOverlayBuckets(
        unclaimed = FeatureCollection(unclaimed),
        inProgress = FeatureCollection(inProgress),
        claimed = FeatureCollection(claimed),
        highlighted = FeatureCollection(highlighted),
    )
}

/**
 * Returns the first [fraction] (`0..1`) of this geographic polyline by cumulative distance, so a
 * path animates along the map at a steady speed even when recorded points are unevenly spaced.
 */
internal fun List<GeoPoint>.sliceByFraction(fraction: Float): List<GeoPoint> = when {
    size < 2 || fraction <= 0f -> emptyList()
    fraction >= 1f -> this
    else -> slicePolylineByDistance(fraction.toDouble())
}

private fun List<GeoPoint>.slicePolylineByDistance(fraction: Double): List<GeoPoint> {
    val longitudeScale = cos(Math.toRadians(first().latitude))
    val segmentLengths = DoubleArray(size - 1) { index ->
        val from = this[index]
        val to = this[index + 1]
        hypot(to.latitude - from.latitude, (to.longitude - from.longitude) * longitudeScale)
    }
    val totalLength = segmentLengths.sum()
    if (totalLength <= 0.0) return this

    val targetLength = totalLength * fraction
    var accumulated = 0.0
    var result: List<GeoPoint>? = null
    var index = 0
    while (index < segmentLengths.size && result == null) {
        val length = segmentLengths[index]
        if (accumulated + length >= targetLength) {
            val ratio = if (length > 0.0) ((targetLength - accumulated) / length).coerceIn(0.0, 1.0) else 1.0
            val from = this[index]
            val to = this[index + 1]
            val tip = GeoPoint(
                latitude = from.latitude + (to.latitude - from.latitude) * ratio,
                longitude = from.longitude + (to.longitude - from.longitude) * ratio,
            )
            result = subList(0, index + 1) + tip
        } else {
            accumulated += length
            index++
        }
    }
    return result ?: this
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
