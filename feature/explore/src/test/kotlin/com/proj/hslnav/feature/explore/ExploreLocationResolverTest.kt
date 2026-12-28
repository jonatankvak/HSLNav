package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.testing.fakes.FakeTerritoryRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreLocationResolverTest {

    private val resolver = ExploreLocationResolver(
        territoryRepository = FakeTerritoryRepository(),
    )

    @Test
    fun pointsInsideHslServiceArea_useDevicePositionLocally() = runTest {
        val espooTapiola = GeoPoint(latitude = 60.1759, longitude = 24.8054)
        val vantaaAirport = GeoPoint(latitude = 60.3168, longitude = 24.9686)
        val kerava = GeoPoint(latitude = 60.4046, longitude = 25.1066)
        val kirkkonummi = GeoPoint(latitude = 60.1238, longitude = 24.4386)

        assertTrue(resolver.isInsideHslServiceArea(HelsinkiCenter))
        assertTrue(resolver.isInsideHslServiceArea(espooTapiola))
        assertTrue(resolver.isInsideHslServiceArea(vantaaAirport))
        assertTrue(resolver.isInsideHslServiceArea(kerava))
        assertTrue(resolver.isInsideHslServiceArea(kirkkonummi))

        assertEquals(espooTapiola, resolver.resolve(fixAt(espooTapiola)))
    }

    @Test
    fun pointsOutsideHslServiceAreaIncludingOpenSeaAndNeighbors_enterCityPreview() = runTest {
        val mountainView = GeoPoint(latitude = 37.4220, longitude = -122.0841)
        val tampere = GeoPoint(latitude = 61.4978, longitude = 23.7610)
        val openGulfOfFinland = GeoPoint(latitude = 59.96, longitude = 25.20)
        val porvoo = GeoPoint(latitude = 60.3932, longitude = 25.6651)

        assertFalse(resolver.isInsideHslServiceArea(mountainView))
        assertFalse(resolver.isInsideHslServiceArea(tampere))
        assertFalse(resolver.isInsideHslServiceArea(openGulfOfFinland))
        assertFalse(resolver.isInsideHslServiceArea(porvoo))

        assertNull(resolver.resolve(fixAt(mountainView)))
    }

    @Test
    fun missingFix_entersCityPreview() = runTest {
        listOf(LocationState.PermissionRequired, LocationState.ProviderDisabled, LocationState.Locating).forEach {
            assertNull(resolver.resolve(it))
        }
    }

    private fun fixAt(position: GeoPoint) =
        LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)
}
