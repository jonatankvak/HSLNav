package com.proj.hslnav.core.data.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NearbyTransitSpatialBucketTest {
    @Test
    fun snapsMinorGpsJitterToSameDeterministicBucket() {
        val base = snapToNearbyTransitBucket(latitude = 60.1699, longitude = 24.9384)
        val jittered = snapToNearbyTransitBucket(latitude = 60.1701, longitude = 24.9382)

        assertEquals(base, jittered)
        assertEquals(601_700, base.bucketLatE4)
        assertEquals(249_380, base.bucketLonE4)
        assertEquals(60.1700, base.snappedLatitude, 0.000001)
        assertEquals(24.9380, base.snappedLongitude, 0.000001)
    }

    @Test
    fun separatesPointsBeyondGridBoundary() {
        val center = snapToNearbyTransitBucket(latitude = 60.1700, longitude = 24.9380)
        val north = snapToNearbyTransitBucket(latitude = 60.1706, longitude = 24.9380)
        val east = snapToNearbyTransitBucket(latitude = 60.1700, longitude = 24.9392)

        assertNotEquals(center, north)
        assertNotEquals(center, east)
    }

    @Test
    fun clampsPolarAndAntimeridianCoordinatesWithinBounds() {
        val northPole = snapToNearbyTransitBucket(latitude = 90.0, longitude = 180.0)
        val southPole = snapToNearbyTransitBucket(latitude = -90.0, longitude = -180.0)

        assertEquals(90.0, northPole.snappedLatitude, 0.000001)
        assertEquals(180.0, northPole.snappedLongitude, 0.000001)
        assertEquals(-90.0, southPole.snappedLatitude, 0.000001)
        assertEquals(-180.0, southPole.snappedLongitude, 0.000001)
    }
}
