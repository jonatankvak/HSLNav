package com.proj.hslnav.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class JourneyModelTest {
    @Test
    fun childStopRollsUpToParentStation() {
        val childStop = JourneyVisitedStop(
            stopId = "HSL:1020601",
            stopName = "Kamppi (M) platform 1",
            stopPosition = GeoPoint(60.1689, 24.9317),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.METRO),
            visitedAtEpochMillis = 1_000L,
            parentStationId = "HSL:1000002",
            parentStationName = "Kamppi",
            parentStationPosition = GeoPoint(60.1690, 24.9318),
        )

        assertEquals("HSL:1000002", childStop.canonicalLocationId)
        val canonical = childStop.toCanonicalLocation()
        assertEquals("HSL:1000002", canonical.id)
        assertEquals("Kamppi", canonical.name)
        assertEquals(TransitLocationKind.STATION, canonical.kind)
        assertEquals(GeoPoint(60.1690, 24.9318), canonical.position)
    }

    @Test
    fun standaloneStopKeepsOwnIdentity() {
        val stop = JourneyVisitedStop(
            stopId = "HSL:1000201",
            stopName = "Suomenlinna (päälaituri)",
            stopPosition = GeoPoint(60.1489, 24.9841),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.FERRY),
            visitedAtEpochMillis = 1_000L,
        )

        assertEquals("HSL:1000201", stop.canonicalLocationId)
        assertEquals(TransitLocationKind.STOP, stop.toCanonicalLocation().kind)
    }
}
