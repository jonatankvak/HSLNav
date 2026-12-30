package com.proj.hslnav.core.data.territory

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TerritoryPolygon
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultTerritoryRepositoryTest {
    private val repository = DefaultTerritoryRepository(BundledTerritoryAssetSource(Dispatchers.Unconfined))

    @Test
    fun loadsCuratedHelsinkiRegionTerritories() = runTest {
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
    fun assignsKnownHelsinkiStationsToExpectedTerritories() = runTest {
        assertEquals("central-helsinki", territoryIdAt(GeoPoint(60.1712, 24.9414))) // Rautatientori
        assertEquals("central-helsinki", territoryIdAt(GeoPoint(60.1689, 24.9317))) // Kamppi
        assertEquals("suomenlinna-islands", territoryIdAt(GeoPoint(60.1489, 24.9841))) // Suomenlinna
        assertEquals("kallio-sornainen", territoryIdAt(GeoPoint(60.1877, 24.9612))) // Sörnäinen
        assertEquals("pasila-vallila", territoryIdAt(GeoPoint(60.1988, 24.9336))) // Pasila
        assertEquals("west-helsinki", territoryIdAt(GeoPoint(60.1587, 24.8832))) // Lauttasaari
        assertEquals("west-helsinki", territoryIdAt(GeoPoint(60.1812, 24.9293))) // Ooppera / Töölö
        assertEquals("east-helsinki", territoryIdAt(GeoPoint(60.2098, 25.0777))) // Itäkeskus
        assertEquals("espoo-tapiola", territoryIdAt(GeoPoint(60.1759, 24.8054))) // Tapiola
        assertEquals("espoo-tapiola", territoryIdAt(GeoPoint(60.2194, 24.8146))) // Leppävaara
        assertEquals("espoo-tapiola", territoryIdAt(GeoPoint(60.2650, 24.8200))) // North-east Espoo
        assertEquals("suomenlinna-islands", territoryIdAt(GeoPoint(60.1672, 24.9635))) // Katajanokka
        assertEquals("suomenlinna-islands", territoryIdAt(GeoPoint(60.1672, 24.9799))) // Katajanokka E
        assertEquals("suomenlinna-islands", territoryIdAt(GeoPoint(60.1750, 24.9840))) // Korkeasaari
        assertEquals("vantaa", territoryIdAt(GeoPoint(60.2619, 24.8549))) // Myyrmäki
        assertEquals("vantaa", territoryIdAt(GeoPoint(60.3189, 24.8298))) // Ajolenkki
        assertEquals("vantaa", territoryIdAt(GeoPoint(60.2923, 25.0441))) // Tikkurila
        assertEquals("vantaa", territoryIdAt(GeoPoint(60.3168, 24.9686))) // Lentoasema
    }

    @Test
    fun positionsBetweenTerritories_areStillInsideTheServiceArea() = runTest {
        val kerava = GeoPoint(60.4046, 25.1066)
        val kirkkonummi = GeoPoint(60.1238, 24.4386)

        assertEquals(ServiceAreaPosition(kerava, territory = null), repository.locateInServiceArea(kerava))
        assertEquals(ServiceAreaPosition(kirkkonummi, territory = null), repository.locateInServiceArea(kirkkonummi))
    }

    @Test
    fun openSeaAndNeighboringMunicipalities_areOutsideTheServiceArea() = runTest {
        assertNull(repository.locateInServiceArea(GeoPoint(61.4978, 23.7610))) // Tampere
        assertNull(repository.locateInServiceArea(GeoPoint(60.3932, 25.6651))) // Porvoo
        assertNull(repository.locateInServiceArea(GeoPoint(59.96, 25.20))) // Open Gulf of Finland
        assertNull(repository.locateInServiceArea(GeoPoint(37.4220, -122.0841))) // Mountain View
    }

    @Test
    fun everyTerritory_isInsideTheServiceArea() = runTest {
        repository.getTerritories().forEach { territory ->
            territory.polygons.flatMap(TerritoryPolygon::exteriorRing).forEach { corner ->
                assertNotNull("${territory.id} at $corner", repository.locateInServiceArea(corner))
            }
        }
    }

    @Test
    fun bundledTerritoryPolygonsHaveNoOverlappingInteriors() = runTest {
        val territories = repository.getTerritories()

        // 1. Check all pairs of polygon edges for proper crossings
        for (i in territories.indices) {
            for (j in i + 1 until territories.size) {
                val aPolygons = territories[i].polygons
                val bPolygons = territories[j].polygons
                for (polyA in aPolygons) {
                    for (polyB in bPolygons) {
                        assertNoEdgeCrossings(territories[i].id, polyA, territories[j].id, polyB)
                        assertNoStrictInteriorVertices(territories[i].id, polyA, territories[j].id, polyB)
                        assertNoStrictInteriorVertices(territories[j].id, polyB, territories[i].id, polyA)
                    }
                }
            }
        }

        // 2. Dense grid scan across the entire bundled bounding box + seam regions
        val allPoints = territories.flatMap { t -> t.polygons.flatMap { it.exteriorRing } }
        val minLat = allPoints.minOf(GeoPoint::latitude)
        val maxLat = allPoints.maxOf(GeoPoint::latitude)
        val minLon = allPoints.minOf(GeoPoint::longitude)
        val maxLon = allPoints.maxOf(GeoPoint::longitude)

        val steps = 80
        for (latIdx in 0..steps) {
            val lat = minLat + (maxLat - minLat) * latIdx / steps
            for (lonIdx in 0..steps) {
                val lon = minLon + (maxLon - minLon) * lonIdx / steps
                val point = GeoPoint(lat, lon)
                val strictlyInside = territories.filter { territory ->
                    territory.polygons.any { polygon -> isStrictlyInsidePolygon(point, polygon) }
                }
                assertTrue(
                    "Point ($lat, $lon) is strictly inside multiple territories: ${strictlyInside.map { it.id }}",
                    strictlyInside.size <= 1,
                )
            }
        }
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

    private suspend fun territoryIdAt(position: GeoPoint): String? =
        repository.locateInServiceArea(position)?.territory?.id

    private fun assertNoEdgeCrossings(
        idA: String,
        polyA: TerritoryPolygon,
        idB: String,
        polyB: TerritoryPolygon,
    ) {
        val ringA = polyA.exteriorRing
        val ringB = polyB.exteriorRing
        for (a in ringA.indices) {
            val a1 = ringA[a]
            val a2 = ringA[(a + 1) % ringA.size]
            for (b in ringB.indices) {
                val b1 = ringB[b]
                val b2 = ringB[(b + 1) % ringB.size]
                assertFalse(
                    "Territories $idA and $idB have crossing edges: ($a1->$a2) vs ($b1->$b2)",
                    segmentsProperlyIntersect(a1, a2, b1, b2),
                )
            }
        }
    }

    private fun assertNoStrictInteriorVertices(
        sourceId: String,
        sourcePoly: TerritoryPolygon,
        otherId: String,
        otherPoly: TerritoryPolygon,
    ) {
        val ring = sourcePoly.exteriorRing
        for (index in ring.indices) {
            val vertex = ring[index]
            val next = ring[(index + 1) % ring.size]
            val midpoint = GeoPoint(
                latitude = (vertex.latitude + next.latitude) / 2.0,
                longitude = (vertex.longitude + next.longitude) / 2.0,
            )
            assertFalse(
                "Vertex $vertex of $sourceId lies strictly inside $otherId",
                isStrictlyInsidePolygon(vertex, otherPoly),
            )
            assertFalse(
                "Edge midpoint $midpoint of $sourceId lies strictly inside $otherId",
                isStrictlyInsidePolygon(midpoint, otherPoly),
            )
        }
    }

    private fun isStrictlyInsidePolygon(point: GeoPoint, polygon: TerritoryPolygon): Boolean {
        if (!TerritoryMatcher.containsPoint(point, polygon)) return false
        return !isOnRingBoundary(point, polygon.exteriorRing)
    }

    private fun isOnRingBoundary(point: GeoPoint, ring: List<GeoPoint>): Boolean {
        val epsilon = 1e-9
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            val cross = (point.latitude - a.latitude) * (b.longitude - a.longitude) -
                (point.longitude - a.longitude) * (b.latitude - a.latitude)
            if (abs(cross) <= epsilon &&
                point.longitude in (
                    min(
                        a.longitude,
                        b.longitude,
                    ) - epsilon
                    )..(max(a.longitude, b.longitude) + epsilon) &&
                point.latitude in (min(a.latitude, b.latitude) - epsilon)..(max(a.latitude, b.latitude) + epsilon)
            ) {
                return true
            }
        }
        return false
    }

    private fun segmentsProperlyIntersect(
        a1: GeoPoint,
        a2: GeoPoint,
        b1: GeoPoint,
        b2: GeoPoint,
    ): Boolean {
        val d1 = orientation(a1, a2, b1)
        val d2 = orientation(a1, a2, b2)
        val d3 = orientation(b1, b2, a1)
        val d4 = orientation(b1, b2, a2)
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) &&
            ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))
    }

    private fun orientation(a: GeoPoint, b: GeoPoint, c: GeoPoint): Int {
        val value = (b.longitude - a.longitude) * (c.latitude - a.latitude) -
            (b.latitude - a.latitude) * (c.longitude - a.longitude)
        return when {
            value > 1e-12 -> 1
            value < -1e-12 -> -1
            else -> 0
        }
    }
}
