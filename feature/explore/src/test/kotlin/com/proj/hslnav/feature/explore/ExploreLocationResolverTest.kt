package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreLocationResolverTest {

    private val resolver = ExploreLocationResolver(
        territoryRepository = FakeTerritoryRepository(),
    )

    @Test
    fun pointsInsideHslServiceArea_useDevicePositionLocally() {
        val espooTapiola = GeoPoint(latitude = 60.1759, longitude = 24.8054)
        val vantaaAirport = GeoPoint(latitude = 60.3168, longitude = 24.9686)
        val kerava = GeoPoint(latitude = 60.4046, longitude = 25.1066)
        val kirkkonummi = GeoPoint(latitude = 60.1238, longitude = 24.4386)

        assertTrue(resolver.isInsideHslServiceArea(HelsinkiCenter))
        assertTrue(resolver.isInsideHslServiceArea(espooTapiola))
        assertTrue(resolver.isInsideHslServiceArea(vantaaAirport))
        assertTrue(resolver.isInsideHslServiceArea(kerava))
        assertTrue(resolver.isInsideHslServiceArea(kirkkonummi))

        val resolved = resolver.resolve(fixAt(espooTapiola))
        assertEquals(espooTapiola, resolved.anchorPosition)
        assertEquals(ExploreAnchorMode.DEVICE_LOCATION, resolved.mode)
        assertFalse(resolved.isCityPreview)
    }

    @Test
    fun pointsOutsideHslServiceAreaIncludingOpenSeaAndNeighbors_enterCityPreview() {
        val mountainView = GeoPoint(latitude = 37.4220, longitude = -122.0841)
        val tampere = GeoPoint(latitude = 61.4978, longitude = 23.7610)
        val openGulfOfFinland = GeoPoint(latitude = 59.96, longitude = 25.20)
        val porvoo = GeoPoint(latitude = 60.3932, longitude = 25.6651)

        assertFalse(resolver.isInsideHslServiceArea(mountainView))
        assertFalse(resolver.isInsideHslServiceArea(tampere))
        assertFalse(resolver.isInsideHslServiceArea(openGulfOfFinland))
        assertFalse(resolver.isInsideHslServiceArea(porvoo))

        val resolved = resolver.resolve(fixAt(mountainView))
        assertEquals(HelsinkiCenter, resolved.anchorPosition)
        assertEquals(ExploreAnchorMode.CITY_PREVIEW_OUTSIDE_HSL, resolved.mode)
        assertTrue(resolved.isCityPreview)
    }

    @Test
    fun missingFix_entersCityPreviewWithNoFix() {
        listOf(LocationState.PermissionRequired, LocationState.ProviderDisabled, LocationState.Locating).forEach {
            val resolved = resolver.resolve(it)

            assertEquals(HelsinkiCenter, resolved.anchorPosition)
            assertEquals(ExploreAnchorMode.CITY_PREVIEW_NO_FIX, resolved.mode)
            assertTrue(resolved.isCityPreview)
        }
    }

    private fun fixAt(position: GeoPoint) =
        LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)
}
