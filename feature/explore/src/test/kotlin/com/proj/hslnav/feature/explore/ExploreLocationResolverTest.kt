package com.proj.hslnav.feature.explore

import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.maps.HelsinkiCenter
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Territory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreLocationResolverTest {

    private val resolver = ExploreLocationResolver(
        territoryRepository = object : TerritoryRepository {
            override fun getTerritories(): List<Territory> = emptyList()

            override fun findTerritory(position: GeoPoint): Territory? = null
        },
    )

    @Test
    fun pointsInsideHslServiceArea_useDevicePositionLocally() {
        val espooTapiola = GeoPoint(latitude = 60.1759, longitude = 24.8054)
        val vantaaAirport = GeoPoint(latitude = 60.3168, longitude = 24.9686)
        val kerava = GeoPoint(latitude = 60.4046, longitude = 25.1066)
        val kirkkonummi = GeoPoint(latitude = 60.1238, longitude = 24.4386)

        assertTrue(resolver.isInsideHslRegion(HelsinkiCenter))
        assertTrue(resolver.isInsideHslRegion(espooTapiola))
        assertTrue(resolver.isInsideHslRegion(vantaaAirport))
        assertTrue(resolver.isInsideHslRegion(kerava))
        assertTrue(resolver.isInsideHslRegion(kirkkonummi))

        val resolved = resolver.resolve(espooTapiola)
        assertEquals(espooTapiola, resolved.anchorPosition)
        assertEquals(ExploreLocationMode.LOCAL, resolved.mode)
        assertFalse(resolved.isExploringRemotely)
    }

    @Test
    fun pointsOutsideHslPolygonIncludingOpenSeaAndNeighbors_anchorRemotely() {
        val mountainView = GeoPoint(latitude = 37.4220, longitude = -122.0841)
        val tampere = GeoPoint(latitude = 61.4978, longitude = 23.7610)
        val openGulfOfFinland = GeoPoint(latitude = 59.96, longitude = 25.20)
        val porvoo = GeoPoint(latitude = 60.3932, longitude = 25.6651)

        assertFalse(resolver.isInsideHslRegion(mountainView))
        assertFalse(resolver.isInsideHslRegion(tampere))
        assertFalse(resolver.isInsideHslRegion(openGulfOfFinland))
        assertFalse(resolver.isInsideHslRegion(porvoo))

        val resolved = resolver.resolve(mountainView)
        assertEquals(HelsinkiCenter, resolved.anchorPosition)
        assertEquals(ExploreLocationMode.REMOTE_OUTSIDE_HSL, resolved.mode)
        assertTrue(resolved.isExploringRemotely)
    }

    @Test
    fun nullDevicePosition_anchorsRemotelyAsUnavailable() {
        val resolved = resolver.resolve(null)

        assertEquals(HelsinkiCenter, resolved.anchorPosition)
        assertEquals(ExploreLocationMode.REMOTE_UNAVAILABLE, resolved.mode)
        assertTrue(resolved.isExploringRemotely)
    }
}
