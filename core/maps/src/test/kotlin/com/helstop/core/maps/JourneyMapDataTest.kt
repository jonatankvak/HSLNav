package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyPathPoint
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyMapDataTest {
    private val pasila = GeoPoint(60.1989, 24.9333)
    private val trainPlatform = platform("HSL:train", GeoPoint(60.1985, 24.9330), TransitMode.COMMUTER_RAIL)
    private val tramPlatform = platform("HSL:tram", GeoPoint(60.1992, 24.9340), TransitMode.TRAM)
    private val lasipalatsi = visitedStop("HSL:lasipalatsi", GeoPoint(60.1705, 24.9370), TransitMode.TRAM)

    @Test
    fun platformsOfOneStationAreDrawnOnceAtTheStationWithAllTheirModes() {
        val map = journey(tramPlatform, trainPlatform).toMapData()

        val station = map.locations.single()
        assertEquals("HSL:pasila", station.id)
        assertEquals("Pasila", station.name)
        assertEquals(pasila, station.position)
        assertEquals(TransitLocationKind.STATION, station.kind)
        assertEquals(setOf(TransitMode.TRAM, TransitMode.COMMUTER_RAIL), station.modes)
        assertEquals("1 place", map.locationCountText)
    }

    @Test
    fun revisitedLocationsAreDrawnOnceInTheOrderOfTheirFirstVisit() {
        val map = journey(lasipalatsi, trainPlatform, lasipalatsi, tramPlatform).toMapData()

        assertEquals(listOf("HSL:lasipalatsi", "HSL:pasila"), map.locations.map { it.id })
        assertEquals(lasipalatsi.stopPosition, map.locations.first().position)
        assertEquals(TransitLocationKind.STOP, map.locations.first().kind)
        assertEquals("2 places", map.locationCountText)
    }

    @Test
    fun onlyNewDiscoveriesAreMarkedAsNew() {
        val journey = journey(lasipalatsi, trainPlatform)

        val withNewStation = journey.toMapData(newlyDiscoveredIds = setOf("HSL:pasila"))

        assertEquals(listOf(false, true), withNewStation.locations.map { it.newlyDiscovered })
        assertTrue(withNewStation.locations.all { it.discovered })
        assertTrue(journey.toMapData().locations.none { it.newlyDiscovered })
    }

    @Test
    fun theTrailKeepsTheRecordedPath() {
        val path = listOf(GeoPoint(60.17, 24.94), GeoPoint(60.18, 24.93), GeoPoint(60.17, 24.94))

        val map = journey(lasipalatsi, path = path).toMapData()

        assertEquals(JourneyTrail(id = "journey", points = path), map.trail)
    }

    @Test
    fun theTrailIsCutWhereRidesStartAndEnd() {
        val map = journey(lasipalatsi).copy(
            path = (0..6).map { JourneyPathPoint(point(it), recordedAtEpochMillis = it * 10L) },
            rides = listOf(
                ride(TransitMode.METRO, boardedAt = 0L, exitedAt = 20L),
                ride(mode = null, boardedAt = 34L, exitedAt = 46L),
                ride(TransitMode.TRAM, boardedAt = 46L, exitedAt = 60L),
            ),
        ).toMapData()

        assertEquals(
            listOf(
                TransitMode.METRO to listOf(point(0), point(1), point(2)),
                null to listOf(point(2), point(3)),
                null to listOf(point(3), point(4), point(5)),
                TransitMode.TRAM to listOf(point(5), point(6)),
            ),
            map.sections.map { it.mode to it.points },
        )
        assertEquals("every section has its own id", 4, map.sections.distinctBy { it.id }.size)
    }

    @Test
    fun aJourneyWithoutSavedRidesIsOneSectionWithoutAMode() {
        val path = listOf(point(0), point(1), point(2))

        val section = journey(lasipalatsi, path = path).toMapData().sections.single()

        assertNull(section.mode)
        assertEquals(path, section.points)
    }

    @Test
    fun boundsHoldTheTrailAndTheLocationsBesideIt() {
        val map = journey(lasipalatsi, trainPlatform, path = listOf(GeoPoint(60.16, 24.95))).toMapData()

        assertEquals(
            GeoBounds(south = 60.16, west = pasila.longitude, north = pasila.latitude, east = 24.95),
            map.bounds(minSpanDegrees = 0.001),
        )
    }

    @Test
    fun aJourneyWithoutPathAndStopsHasNoBounds() {
        assertNull(journey().toMapData().bounds(minSpanDegrees = 0.001))
    }

    private fun point(index: Int) = GeoPoint(60.17 + index * 0.001, 24.94)

    private fun ride(mode: TransitMode?, boardedAt: Long, exitedAt: Long) = JourneyRide(
        vehicle = null,
        boardingStopId = "HSL:from",
        boardedAtEpochMillis = boardedAt,
        exitStopId = "HSL:to",
        exitedAtEpochMillis = exitedAt,
        mode = mode,
    )

    private fun journey(vararg stops: JourneyVisitedStop, path: List<GeoPoint> = emptyList()) = Journey(
        id = "journey",
        title = "Journey",
        source = JourneySource.LIVE_GPS,
        startedAtEpochMillis = 0L,
        finishedAtEpochMillis = 1L,
        visitedStops = stops.toList(),
        path = path.map { JourneyPathPoint(it, recordedAtEpochMillis = 0L) },
    )

    private fun visitedStop(id: String, position: GeoPoint, mode: TransitMode) = JourneyVisitedStop(
        stopId = id,
        stopName = id,
        stopPosition = position,
        stopKind = TransitLocationKind.STOP,
        modes = setOf(mode),
        visitedAtEpochMillis = 0L,
    )

    private fun platform(id: String, position: GeoPoint, mode: TransitMode) = visitedStop(id, position, mode).copy(
        parentStationId = "HSL:pasila",
        parentStationName = "Pasila",
        parentStationPosition = pasila,
    )
}
