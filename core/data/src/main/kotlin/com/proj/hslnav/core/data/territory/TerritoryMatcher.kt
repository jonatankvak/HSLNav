package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object TerritoryMatcher {
    private const val EPSILON = 1e-9

    fun findTerritory(
        position: GeoPoint,
        territories: List<Territory>,
    ): Territory? = territories.firstOrNull { territory ->
        territory.polygons.any { polygon -> containsPoint(position, polygon) }
    }

    fun findTerritoryId(
        position: GeoPoint,
        territories: List<Territory>,
    ): String? = findTerritory(position, territories)?.id

    fun containsPoint(
        point: GeoPoint,
        polygon: TerritoryPolygon,
    ): Boolean {
        if (!ringContainsOrOnBoundary(point, polygon.exteriorRing)) return false
        return polygon.holes.none { hole -> ringStrictlyInside(point, hole) }
    }

    private fun ringContainsOrOnBoundary(
        point: GeoPoint,
        ring: List<GeoPoint>,
    ): Boolean {
        if (isOnBoundary(point, ring)) return true
        return rayCastInside(point, ring)
    }

    private fun ringStrictlyInside(
        point: GeoPoint,
        ring: List<GeoPoint>,
    ): Boolean {
        if (isOnBoundary(point, ring)) return false
        return rayCastInside(point, ring)
    }

    private fun isOnBoundary(
        point: GeoPoint,
        ring: List<GeoPoint>,
    ): Boolean {
        val count = ring.size
        for (index in 0 until count) {
            val start = ring[index]
            val end = ring[(index + 1) % count]
            if (isPointOnSegment(point, start, end)) return true
        }
        return false
    }

    private fun isPointOnSegment(
        p: GeoPoint,
        a: GeoPoint,
        b: GeoPoint,
    ): Boolean {
        val cross = (p.latitude - a.latitude) * (b.longitude - a.longitude) -
            (p.longitude - a.longitude) * (b.latitude - a.latitude)
        if (abs(cross) > EPSILON) return false

        val minLon = min(a.longitude, b.longitude) - EPSILON
        val maxLon = max(a.longitude, b.longitude) + EPSILON
        val minLat = min(a.latitude, b.latitude) - EPSILON
        val maxLat = max(a.latitude, b.latitude) + EPSILON
        return p.longitude in minLon..maxLon && p.latitude in minLat..maxLat
    }

    private fun rayCastInside(
        point: GeoPoint,
        ring: List<GeoPoint>,
    ): Boolean {
        var inside = false
        val count = ring.size
        var j = count - 1
        for (i in 0 until count) {
            val xi = ring[i].longitude
            val yi = ring[i].latitude
            val xj = ring[j].longitude
            val yj = ring[j].latitude

            val intersects = ((yi > point.latitude) != (yj > point.latitude)) &&
                (point.longitude < (xj - xi) * (point.latitude - yi) / (yj - yi) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}
