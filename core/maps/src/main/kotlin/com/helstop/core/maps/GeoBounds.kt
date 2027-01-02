package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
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
