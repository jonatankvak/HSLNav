package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TerritoryPolygon
import javax.inject.Inject

enum class ExploreAnchorMode {
    DEVICE_LOCATION,
    CITY_PREVIEW_OUTSIDE_HSL,
    CITY_PREVIEW_NO_FIX,
}

data class ResolvedExploreLocation(
    val anchorPosition: GeoPoint,
    val mode: ExploreAnchorMode,
) {
    val isCityPreview: Boolean
        get() = mode != ExploreAnchorMode.DEVICE_LOCATION
}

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

/**
 * Resolves the active Explore anchor against bundled HSL territories and the HSL Service Area
 * polygon. Devices outside the HSL Service Area (or without a GPS fix) stay anchored to central
 * Helsinki in City Preview.
 */
class ExploreLocationResolver @Inject constructor(
    private val territoryRepository: TerritoryRepository,
) {

    fun isInsideHslServiceArea(position: GeoPoint): Boolean =
        territoryRepository.findTerritory(position) != null ||
            TerritoryMatcher.containsPoint(position, HslServiceAreaPolygon)

    fun resolve(locationState: LocationState): ResolvedExploreLocation = when {
        locationState !is LocationState.Fix -> ResolvedExploreLocation(
            anchorPosition = HelsinkiCenter,
            mode = ExploreAnchorMode.CITY_PREVIEW_NO_FIX,
        )

        isInsideHslServiceArea(locationState.position) -> ResolvedExploreLocation(
            anchorPosition = locationState.position,
            mode = ExploreAnchorMode.DEVICE_LOCATION,
        )

        else -> ResolvedExploreLocation(
            anchorPosition = HelsinkiCenter,
            mode = ExploreAnchorMode.CITY_PREVIEW_OUTSIDE_HSL,
        )
    }
}
