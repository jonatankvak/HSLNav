package com.proj.hslnav.core.maps

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.proj.hslnav.core.model.GeoPoint
import kotlin.math.cos
import org.maplibre.spatialk.geojson.BoundingBox

internal data class GeoBounds(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
) {
    val center: GeoPoint
        get() = GeoPoint(latitude = (south + north) / 2, longitude = (west + east) / 2)

    fun toBoundingBox() = BoundingBox(
        southwest = GeoPoint(latitude = south, longitude = west).toPosition(),
        northeast = GeoPoint(latitude = north, longitude = east).toPosition(),
    )
}

/** Returns the projection that centers these bounds inside [size], keeping their proportions. */
internal fun GeoBounds.projectionInto(size: Size): (GeoPoint) -> Offset {
    val center = center
    // A degree of longitude is shorter than a degree of latitude this far north.
    val longitudeScale = cos(Math.toRadians(center.latitude))
    val scale = minOf(size.width / ((east - west) * longitudeScale), size.height / (north - south))
    return { point ->
        Offset(
            x = (size.width / 2 + (point.longitude - center.longitude) * longitudeScale * scale).toFloat(),
            y = (size.height / 2 - (point.latitude - center.latitude) * scale).toFloat(),
        )
    }
}

/** The area around these points, at least [minSpanDegrees] wide and high so one stop is not shown too close. */
internal fun List<GeoPoint>.toBounds(minSpanDegrees: Double): GeoBounds? {
    if (isEmpty()) return null
    val south = minOf(GeoPoint::latitude)
    val north = maxOf(GeoPoint::latitude)
    val west = minOf(GeoPoint::longitude)
    val east = maxOf(GeoPoint::longitude)
    val latitudeMargin = ((minSpanDegrees - (north - south)) / 2).coerceAtLeast(0.0)
    val longitudeMargin = ((minSpanDegrees - (east - west)) / 2).coerceAtLeast(0.0)
    return GeoBounds(
        south = south - latitudeMargin,
        west = west - longitudeMargin,
        north = north + latitudeMargin,
        east = east + longitudeMargin,
    )
}
