package com.proj.hslnav.core.maps

import com.proj.hslnav.core.model.GeoPoint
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

/** The area around these points, at least [MinSpanDegrees] wide so one stop is not shown too close. */
internal fun List<GeoPoint>.toBounds(): GeoBounds? {
    if (isEmpty()) return null
    val south = minOf(GeoPoint::latitude)
    val north = maxOf(GeoPoint::latitude)
    val west = minOf(GeoPoint::longitude)
    val east = maxOf(GeoPoint::longitude)
    val latitudeMargin = ((MinSpanDegrees - (north - south)) / 2).coerceAtLeast(0.0)
    val longitudeMargin = ((MinSpanDegrees - (east - west)) / 2).coerceAtLeast(0.0)
    return GeoBounds(
        south = south - latitudeMargin,
        west = west - longitudeMargin,
        north = north + latitudeMargin,
        east = east + longitudeMargin,
    )
}

private const val MinSpanDegrees = 0.008
