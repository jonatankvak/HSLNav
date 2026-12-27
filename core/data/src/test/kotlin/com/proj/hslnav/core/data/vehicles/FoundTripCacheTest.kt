package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FoundTripCacheTest {
    @Test
    fun dropsTheTripThatWasNotNeededForTheLongestTime() {
        val cache = FoundTripCache(maxSize = 2)
        cache[key(1)] = trip("a")
        cache[key(2)] = trip("b")
        cache[key(1)]
        cache[key(3)] = trip("c")

        assertEquals("a", cache[key(1)]?.id)
        assertNull(cache[key(2)])
        assertEquals("c", cache[key(3)]?.id)
    }

    private fun key(departureSeconds: Int) = NetworkTripKey(
        routeId = "HSL:1003",
        directionId = 0,
        serviceDate = "2026-12-23",
        departureSeconds = departureSeconds,
    )

    private fun trip(id: String) = VehicleTrip(id = id, serviceDate = LocalDate.of(2026, 12, 23), stops = emptyList())
}
