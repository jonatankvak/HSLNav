package com.proj.hslnav.core.maps

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.proj.hslnav.core.model.GeoPoint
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

    @Test
    fun projectionFillsTheLimitingSideAndCentersTheOther() {
        // At 60° north, 0.02° of longitude is as long as 0.01° of latitude.
        val bounds = GeoBounds(south = 59.995, west = 24.93, north = 60.005, east = 24.95)
        val toOffset = bounds.projectionInto(Size(300f, 100f))

        assertOffset(Offset(150f, 50f), toOffset(bounds.center))
        assertOffset(Offset(100f, 0f), toOffset(GeoPoint(bounds.north, bounds.west)))
        assertOffset(Offset(200f, 100f), toOffset(GeoPoint(bounds.south, bounds.east)))
    }

    @Test
    fun projectionOfOneStopIsInTheMiddle() {
        val stop = GeoPoint(60.17, 24.94)
        val toOffset = checkNotNull(listOf(stop).toBounds(MinSpan)).projectionInto(Size(300f, 100f))

        assertOffset(Offset(150f, 50f), toOffset(stop))
    }

    private fun assertOffset(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    private companion object {
        const val MinSpan = 0.008
    }
}
