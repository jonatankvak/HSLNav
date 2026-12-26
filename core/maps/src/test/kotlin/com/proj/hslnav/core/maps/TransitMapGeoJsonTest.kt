package com.proj.hslnav.core.maps

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.dominantTransitMode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

class TransitMapGeoJsonTest {

    @Test
    fun openFreeMapStyleUrisPointToKeylessOpenFreeMapEndpoints() {
        assertEquals(
            "https://tiles.openfreemap.org/styles/liberty",
            OpenFreeMapLibertyStyleUri,
        )
        assertEquals(
            "https://tiles.openfreemap.org/styles/positron",
            OpenFreeMapPositronStyleUri,
        )
    }

    @Test
    fun dominantTransitModeFollowsDesignMdHierarchyPrecedence() {
        assertEquals(
            TransitMode.METRO,
            setOf(TransitMode.BUS, TransitMode.TRAM, TransitMode.METRO).dominantTransitMode(),
        )
        assertEquals(
            TransitMode.COMMUTER_RAIL,
            setOf(TransitMode.BUS, TransitMode.TRAM, TransitMode.COMMUTER_RAIL).dominantTransitMode(),
        )
        assertEquals(TransitMode.FERRY, setOf(TransitMode.BUS, TransitMode.FERRY).dominantTransitMode())
        assertEquals(TransitMode.TRAM, setOf(TransitMode.BUS, TransitMode.TRAM).dominantTransitMode())
        assertEquals(TransitMode.BUS, setOf(TransitMode.BUS).dominantTransitMode())
        assertEquals(TransitMode.OTHER, emptySet<TransitMode>().dominantTransitMode())
    }

    @Test
    fun transitMapItemsPartitionByDiscoveryKindModeAndNearbyGlint() {
        val items = listOf(
            TransitMapItem(
                id = "HSL:1020601",
                name = "Rautatientori",
                position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
                kind = TransitLocationKind.STATION,
                modes = setOf(TransitMode.METRO, TransitMode.TRAM),
                discovered = true,
                newlyDiscovered = true,
            ),
            TransitMapItem(
                id = "HSL:1040111",
                name = "Kamppi",
                position = GeoPoint(latitude = 60.1690, longitude = 24.9333),
                kind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.BUS),
                discovered = true,
                newlyDiscovered = false,
            ),
            TransitMapItem(
                id = "HSL:1111101",
                name = "Hakaniemi",
                position = GeoPoint(latitude = 60.1795, longitude = 24.9502),
                kind = TransitLocationKind.STATION,
                modes = setOf(TransitMode.METRO),
                discovered = false,
                newlyDiscovered = true, // ignored when undiscovered
            ),
        )

        val buckets = items.partitionToFeatureCollections()

        assertEquals(1, buckets.undiscovered.features.size)
        assertEquals(1, buckets.undiscoveredNearbyGlint.features.size)
        assertEquals(1, buckets.discoveredStops.features.size)
        assertEquals(1, buckets.discoveredStations.features.size)

        val stationFeature = buckets.discoveredStations.features.single()
        assertEquals(24.9414, stationFeature.geometry.longitude, 0.00001)
        assertEquals(60.1712, stationFeature.geometry.latitude, 0.00001)
        assertEquals("HSL:1020601", stationFeature.properties[PropertyId]?.jsonPrimitive?.contentOrNull)
        assertEquals("Rautatientori", stationFeature.properties[PropertyName]?.jsonPrimitive?.contentOrNull)
        assertEquals("STATION", stationFeature.properties[PropertyKind]?.jsonPrimitive?.contentOrNull)
        assertEquals("METRO", stationFeature.properties[PropertyPrimaryMode]?.jsonPrimitive?.contentOrNull)
        assertEquals(true, stationFeature.properties[PropertyDiscovered]?.jsonPrimitive?.booleanOrNull)
        assertEquals(true, stationFeature.properties[PropertyNewlyDiscovered]?.jsonPrimitive?.booleanOrNull)

        val stopFeature = buckets.discoveredStops.features.single()
        assertEquals("BUS", stopFeature.properties[PropertyPrimaryMode]?.jsonPrimitive?.contentOrNull)
        assertEquals(false, stopFeature.properties[PropertyNewlyDiscovered]?.jsonPrimitive?.booleanOrNull)

        val undiscoveredFeature = buckets.undiscovered.features.single()
        assertEquals(false, undiscoveredFeature.properties[PropertyDiscovered]?.jsonPrimitive?.booleanOrNull)
        assertEquals(false, undiscoveredFeature.properties[PropertyNewlyDiscovered]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun territoryOverlaysAutoCloseRingsPartitionByStatusAndSkipDegeneratePolygons() {
        val openTriangle = listOf(
            GeoPoint(60.165, 24.930),
            GeoPoint(60.175, 24.930),
            GeoPoint(60.175, 24.950),
        )
        val closedTriangle = openTriangle + openTriangle.first()
        val territories = listOf(
            TerritoryOverlay(
                id = "central-helsinki",
                name = "Central Helsinki",
                rings = listOf(openTriangle),
                status = TerritoryOverlayStatus.CLAIMED,
            ),
            TerritoryOverlay(
                id = "kallio",
                name = "Kallio & Sörnäinen",
                rings = listOf(closedTriangle),
                status = TerritoryOverlayStatus.IN_PROGRESS,
            ),
            TerritoryOverlay(
                id = "suomenlinna",
                name = "Suomenlinna",
                rings = listOf(openTriangle),
                status = TerritoryOverlayStatus.UNCLAIMED,
            ),
            TerritoryOverlay(
                id = "invalid-line",
                name = "Invalid",
                rings = listOf(listOf(GeoPoint(60.16, 24.93), GeoPoint(60.17, 24.94))),
                status = TerritoryOverlayStatus.CLAIMED,
            ),
        )

        val buckets = territories.partitionToFeatureCollections()

        assertEquals(1, buckets.unclaimed.features.size)
        assertEquals(1, buckets.inProgress.features.size)
        assertEquals(1, buckets.claimed.features.size)

        val claimedPolygon = buckets.claimed.features.single().geometry
        val ring = claimedPolygon.coordinates.single()
        assertEquals(4, ring.size)
        assertEquals(ring.first(), ring.last())
        assertEquals(24.930, ring.first().longitude, 0.00001)
        assertEquals(60.165, ring.first().latitude, 0.00001)
    }

    @Test
    fun journeyTrailsFilterShortTrailsAndPreservePointOrder() {
        val trails = listOf(
            JourneyTrail(
                id = "single-point",
                points = listOf(GeoPoint(60.17, 24.94)),
            ),
            JourneyTrail(
                id = "tram-4",
                points = listOf(
                    GeoPoint(60.1699, 24.9384),
                    GeoPoint(60.1712, 24.9414),
                    GeoPoint(60.1750, 24.9450),
                ),
                isActive = true,
            ),
        )

        val collection = trails.toTrailFeatureCollection()

        assertEquals(1, collection.features.size)
        val feature = collection.features.single()
        assertEquals("tram-4", feature.properties[PropertyId]?.jsonPrimitive?.contentOrNull)
        assertEquals(true, feature.properties[PropertyIsActive]?.jsonPrimitive?.booleanOrNull)
        assertEquals(3, feature.geometry.coordinates.size)
        assertEquals(24.9384, feature.geometry.coordinates.first().longitude, 0.00001)
        assertEquals(60.1750, feature.geometry.coordinates.last().latitude, 0.00001)
    }

    @Test
    fun pickNearestFeatureId_prefersClosestStopOverFrontMostRenderOrder() {
        val discoveredFrontMost = Feature<Geometry, JsonObject?>(
            geometry = Point(Position(longitude = 24.9414, latitude = 60.1712)),
            properties = buildJsonObject { put(PropertyId, "HSL:discovered") },
        )
        val undiscoveredUnderTap = Feature<Geometry, JsonObject?>(
            geometry = Point(Position(longitude = 24.9400, latitude = 60.1700)),
            properties = buildJsonObject { put(PropertyId, "HSL:undiscovered") },
        )

        val picked = pickNearestFeatureId(
            features = listOf(discoveredFrontMost, undiscoveredUnderTap),
            tapPosition = Position(longitude = 24.9401, latitude = 60.1701),
        )

        assertEquals("HSL:undiscovered", picked)
    }

    @Test
    fun pickNearestFeatureId_fallsBackToFirstWhenTapPositionIsNullAndReturnsNullWhenEmpty() {
        val first = Feature<Geometry, JsonObject?>(
            geometry = Point(Position(longitude = 24.9414, latitude = 60.1712)),
            properties = buildJsonObject { put(PropertyId, "HSL:first") },
        )

        assertEquals("HSL:first", pickNearestFeatureId(listOf(first), tapPosition = null))
        assertNull(pickNearestFeatureId(emptyList(), tapPosition = Position(24.94, 60.17)))
    }

    @Test
    fun userPositionConvertsToEmptyOrSinglePointFeatureCollection() {
        assertTrue(null.toUserFeatureCollection().features.isEmpty())

        val userFeatures = HelsinkiCenter.toUserFeatureCollection()
        assertEquals(1, userFeatures.features.size)
        assertEquals(HelsinkiCenter.longitude, userFeatures.features.single().geometry.longitude, 0.00001)
        assertEquals(HelsinkiCenter.latitude, userFeatures.features.single().geometry.latitude, 0.00001)
    }
}
