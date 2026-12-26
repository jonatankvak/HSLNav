package com.proj.hslnav.fakeride

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeRideRequestTest {
    @Test
    fun readsEveryOption() {
        assertEquals(
            FakeRideRequest(LiveVehicleId(40, 446), TransitMode.COMMUTER_RAIL, "I", GeoPoint(60.2, 24.9)),
            FakeRideRequest.parse(vehicle = "40/446", mode = "train", route = "I", near = "60.2,24.9"),
        )
    }

    @Test
    fun rejectsOptionsItCannotRead() {
        listOf(
            { FakeRideRequest.parse(vehicle = "446", mode = null, route = null, near = null) },
            { FakeRideRequest.parse(vehicle = "40/foo/446", mode = null, route = null, near = null) },
            { FakeRideRequest.parse(vehicle = "-40/446", mode = null, route = null, near = null) },
            { FakeRideRequest.parse(vehicle = "40/-446", mode = null, route = null, near = null) },
            { FakeRideRequest.parse(vehicle = null, mode = "rocket", route = null, near = null) },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "Kamppi") },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "60.2,foo,24.9") },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "NaN,24.9") },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "60.2,Infinity") },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "91.0,24.9") },
            { FakeRideRequest.parse(vehicle = null, mode = null, route = null, near = "60.2,-181.0") },
        ).forEach { parse -> assertThrows(IllegalArgumentException::class.java) { parse() } }
    }

    @Test
    fun matchesRouteByNameOrId() {
        val tram = liveVehicle()

        assertTrue(FakeRideRequest(route = "3").matches(tram))
        assertTrue(FakeRideRequest(route = "1003").matches(tram))
        assertFalse(FakeRideRequest(route = "4").matches(tram))
        assertFalse(FakeRideRequest(mode = TransitMode.BUS).matches(tram))
    }
}
