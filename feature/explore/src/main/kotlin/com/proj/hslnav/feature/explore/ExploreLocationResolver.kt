package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.territory.TerritoryMatcher
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TerritoryPolygon
import javax.inject.Inject

enum class ExploreLocationMode {
    LOCAL,
    REMOTE_OUTSIDE_HSL,
    REMOTE_UNAVAILABLE,
}

data class ResolvedExploreLocation(
    val anchorPosition: GeoPoint,
    val mode: ExploreLocationMode,
) {
    val isExploringRemotely: Boolean
        get() = mode != ExploreLocationMode.LOCAL
}

/**
 * Polygon approximating the 9-municipality HSL transit service area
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
 * Resolves the active Explore anchor against bundled HSL territories and the HSL service-area
 * polygon. Devices outside the HSL region (or without a GPS fix) stay anchored to central Helsinki
 * in remote exploration mode.
 */
class ExploreLocationResolver @Inject constructor(
    private val territoryRepository: TerritoryRepository,
) {

    fun isInsideHslRegion(position: GeoPoint): Boolean =
        territoryRepository.findTerritory(position) != null ||
            TerritoryMatcher.containsPoint(position, HslServiceAreaPolygon)

    fun resolve(devicePosition: GeoPoint?): ResolvedExploreLocation = when {
        devicePosition == null -> ResolvedExploreLocation(
            anchorPosition = HelsinkiCenter,
            mode = ExploreLocationMode.REMOTE_UNAVAILABLE,
        )

        isInsideHslRegion(devicePosition) -> ResolvedExploreLocation(
            anchorPosition = devicePosition,
            mode = ExploreLocationMode.LOCAL,
        )

        else -> ResolvedExploreLocation(
            anchorPosition = HelsinkiCenter,
            mode = ExploreLocationMode.REMOTE_OUTSIDE_HSL,
        )
    }
}
