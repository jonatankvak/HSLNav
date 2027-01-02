package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoBoundsTest {
    @Test
    fun containsEveryPoint() {
        val bounds = listOf(GeoPoint(60.16, 24.74), GeoPoint(60.19, 25.01), GeoPoint(60.17, 24.94))
            .toBounds(MinSpan)

        assertEquals(GeoBounds(south = 60.16, west = 24.74, north = 60.19, east = 25.01), bounds)
        assertEquals(60.16, bounds!!.toBoundingBox().southwest.latitude, 0.0)
        assertEquals(25.01, bounds.toBoundingBox().northeast.longitude, 0.0)
    }

    @Test
    fun oneStopIsShownWithItsSurroundings() {
        val stop = GeoPoint(60.17, 24.94)
        val bounds = checkNotNull(listOf(stop).toBounds(MinSpan))

        assertEquals(MinSpan, bounds.north - bounds.south, 1e-9)
        assertEquals(MinSpan, bounds.east - bounds.west, 1e-9)
        assertEquals(stop.latitude, bounds.center.latitude, 1e-9)
        assertEquals(stop.longitude, bounds.center.longitude, 1e-9)
    }

    @Test
    fun nothingToShowHasNoBounds() {
        assertNull(emptyList<GeoPoint>().toBounds(MinSpan))
    }

    private companion object {
        const val MinSpan = 0.008
    }
}
