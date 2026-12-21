package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TerritoryPolygon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultTerritoryRepositoryTest {
    private val repository = DefaultTerritoryRepository(BundledTerritoryAssetSource())

    @Test
    fun loadsCuratedHelsinkiRegionTerritories() {
        val territories = repository.getTerritories()

        assertEquals(8, territories.size)
        assertEquals(
            setOf(
                "central-helsinki",
                "suomenlinna-islands",
                "kallio-sornainen",
                "pasila-vallila",
                "west-helsinki",
                "east-helsinki",
                "espoo-tapiola",
                "vantaa",
            ),
            territories.map { it.id }.toSet(),
        )
    }

    @Test
    fun assignsKnownHelsinkiStationsToExpectedTerritories() {
        assertEquals("central-helsinki", repository.findTerritory(GeoPoint(60.1712, 24.9414))?.id) // Rautatientori
        assertEquals("central-helsinki", repository.findTerritory(GeoPoint(60.1689, 24.9317))?.id) // Kamppi
        assertEquals("suomenlinna-islands", repository.findTerritory(GeoPoint(60.1489, 24.9841))?.id) // Suomenlinna
        assertEquals("kallio-sornainen", repository.findTerritory(GeoPoint(60.1877, 24.9612))?.id) // Sörnäinen
        assertEquals("pasila-vallila", repository.findTerritory(GeoPoint(60.1988, 24.9336))?.id) // Pasila
        assertEquals("west-helsinki", repository.findTerritory(GeoPoint(60.1587, 24.8832))?.id) // Lauttasaari
        assertEquals("west-helsinki", repository.findTerritory(GeoPoint(60.1812, 24.9293))?.id) // Ooppera / Töölö
        assertEquals("east-helsinki", repository.findTerritory(GeoPoint(60.2098, 25.0777))?.id) // Itäkeskus
        assertEquals("espoo-tapiola", repository.findTerritory(GeoPoint(60.1759, 24.8054))?.id) // Tapiola
        assertEquals("vantaa", repository.findTerritory(GeoPoint(60.3168, 24.9686))?.id) // Lentoasema
        assertNull(repository.findTerritory(GeoPoint(61.4978, 23.7610))) // Tampere (outside HSL Region)
    }

    @Test
    fun polygonMatcherExcludesHolesAndIncludesBoundaries() {
        val donut = TerritoryPolygon(
            exteriorRing = listOf(
                GeoPoint(60.0, 24.0),
                GeoPoint(60.0, 25.0),
                GeoPoint(61.0, 25.0),
                GeoPoint(61.0, 24.0),
            ),
            holes = listOf(
                listOf(
                    GeoPoint(60.3, 24.3),
                    GeoPoint(60.3, 24.7),
                    GeoPoint(60.7, 24.7),
                    GeoPoint(60.7, 24.3),
                ),
            ),
        )

        assertTrue(TerritoryMatcher.containsPoint(GeoPoint(60.1, 24.1), donut))
        assertTrue(TerritoryMatcher.containsPoint(GeoPoint(60.0, 24.5), donut))
        assertFalse(TerritoryMatcher.containsPoint(GeoPoint(60.5, 24.5), donut))
        assertFalse(TerritoryMatcher.containsPoint(GeoPoint(59.9, 24.5), donut))
    }
}
