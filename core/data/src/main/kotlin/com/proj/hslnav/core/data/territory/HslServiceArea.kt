package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon

/** A [position] inside the **HSL Service Area**, with its [territory] or null when it is between **Territories**. */
data class ServiceAreaPosition(
    val position: GeoPoint,
    val territory: Territory?,
)

/** Decides what is inside the **HSL Service Area**: every **Territory**, and the approximate [Boundary]. */
object HslServiceArea {
    /**
     * Polygon approximating the nine HSL municipalities (Helsinki, Espoo, Kauniainen, Vantaa, Kerava, Sipoo,
     * Tuusula, Kirkkonummi, Siuntio), excluding open Gulf of Finland waters and neighboring non-HSL municipalities.
     */
    private val Boundary = TerritoryPolygon(
        exteriorRing = listOf(
            GeoPoint(latitude = 60.02, longitude = 24.18),
            GeoPoint(latitude = 59.98, longitude = 24.39),
            GeoPoint(latitude = 60.11, longitude = 24.98),
            GeoPoint(latitude = 60.16, longitude = 25.35),
            GeoPoint(latitude = 60.36, longitude = 25.43),
            GeoPoint(latitude = 60.47, longitude = 25.20),
            GeoPoint(latitude = 60.54, longitude = 25.05),
            GeoPoint(latitude = 60.37, longitude = 24.68),
            GeoPoint(latitude = 60.26, longitude = 24.20),
        ),
    )

    fun locate(position: GeoPoint, territories: List<Territory>): ServiceAreaPosition? {
        val territory = TerritoryMatcher.findTerritory(position, territories)
        val isInside = territory != null || TerritoryMatcher.containsPoint(position, Boundary)
        return if (isInside) ServiceAreaPosition(position, territory) else null
    }
}
