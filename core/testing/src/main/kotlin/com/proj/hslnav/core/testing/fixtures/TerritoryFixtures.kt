package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.model.TerritoryPolygon

fun sampleTerritory(
    id: String = "central",
    name: String = "Central Helsinki",
    targetDiscoveryCount: Int = 16,
    claimDiscoveryCount: Int = 24,
    polygons: List<TerritoryPolygon> = listOf(centralHelsinkiPolygon()),
): Territory = Territory(
    id = id,
    name = name,
    description = "$name exploration territory",
    targetDiscoveryCount = targetDiscoveryCount,
    claimDiscoveryCount = claimDiscoveryCount,
    polygons = polygons,
)

fun sampleCentralHelsinkiTerritory(): Territory = Territory(
    id = "central",
    name = "Central Helsinki",
    description = "Central Helsinki around Rautatientori and Kamppi",
    targetDiscoveryCount = 16,
    claimDiscoveryCount = 24,
    polygons = listOf(centralHelsinkiPolygon()),
)

fun sampleKallioTerritory(): Territory = Territory(
    id = "kallio",
    name = "Kallio & Sörnäinen",
    description = "Kallio and Sörnäinen transit corridor",
    targetDiscoveryCount = 12,
    claimDiscoveryCount = 20,
    polygons = listOf(
        TerritoryPolygon(
            exteriorRing = listOf(
                GeoPoint(latitude = 60.18, longitude = 24.94),
                GeoPoint(latitude = 60.19, longitude = 24.94),
                GeoPoint(latitude = 60.19, longitude = 24.97),
                GeoPoint(latitude = 60.18, longitude = 24.97),
            ),
        ),
    ),
)

fun sampleHelsinkiTerritories(): List<Territory> = listOf(
    sampleCentralHelsinkiTerritory(),
    sampleKallioTerritory(),
)

private fun centralHelsinkiPolygon(): TerritoryPolygon = TerritoryPolygon(
    exteriorRing = listOf(
        GeoPoint(latitude = 60.16, longitude = 24.92),
        GeoPoint(latitude = 60.18, longitude = 24.92),
        GeoPoint(latitude = 60.18, longitude = 24.96),
        GeoPoint(latitude = 60.16, longitude = 24.96),
    ),
)
