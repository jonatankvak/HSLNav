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
}
