package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TerritoryPolygon
import javax.inject.Inject

/**
 * Polygon approximating the 9-municipality HSL Service Area
 * (Helsinki, Espoo, Kauniainen, Vantaa, Kerava, Sipoo, Tuusula, Kirkkonummi, Siuntio),
 * excluding open Gulf of Finland waters and neighboring non-HSL municipalities.
 */
private val HslServiceAreaPolygon = TerritoryPolygon(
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

/** Decides whether the player is inside the HSL Service Area, using the bundled territories and the polygon above. */
class ExploreLocationResolver @Inject constructor(
    private val territoryRepository: TerritoryRepository,
) {

    suspend fun isInsideHslServiceArea(position: GeoPoint): Boolean =
        territoryRepository.findTerritory(position) != null ||
            TerritoryMatcher.containsPoint(position, HslServiceAreaPolygon)

    /** The player's position, or null for City Preview: without a fix or outside the HSL Service Area. */
    suspend fun resolve(locationState: LocationState): GeoPoint? =
        (locationState as? LocationState.Fix)?.position?.takeIf { isInsideHslServiceArea(it) }
}
