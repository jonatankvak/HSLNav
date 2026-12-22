package com.proj.hslnav.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GeoPointTest {
    @Test
    fun acceptsBoundaryCoordinates() {
        assertEquals(GeoPoint(-90.0, 180.0), GeoPoint(-90.0, 180.0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLatitude() {
        GeoPoint(90.1, 24.9)
    }

    @Test
    fun distanceMetersTo_measuresGreatCircleDistance() {
        val helsinki = GeoPoint(60.0, 25.0)

        assertEquals(0, helsinki.distanceMetersTo(helsinki))
        assertEquals(1_112, helsinki.distanceMetersTo(GeoPoint(60.01, 25.0)))
        assertEquals(556, helsinki.distanceMetersTo(GeoPoint(60.0, 25.01)))
    }
}
