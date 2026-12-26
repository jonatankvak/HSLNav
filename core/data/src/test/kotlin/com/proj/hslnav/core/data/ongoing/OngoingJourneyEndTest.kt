package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.OfflinePeriod
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.fixes
import com.proj.hslnav.core.data.rides.offline
import com.proj.hslnav.core.data.rides.rideLog
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60

class OngoingJourneyEndTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 2))

    @Test
    fun endsAQuarterAfterTheLastRide() {
        assertFalse(endsAt(minute = 24, rideEnds = 10))
        assertTrue(endsAt(minute = 25, rideEnds = 10))
    }

    @Test
    fun aRideThatGoesOnNeverEndsTheJourney() {
        assertFalse(endsAt(minute = 200, rideEnds = 10, status = RideStatus.ONGOING))
    }

    @Test
    fun timeUndergroundDoesNotCount() {
        assertFalse(endsAt(minute = 30, rideEnds = 10, fixMinutes = 0..12))
        assertFalse("just came up", endsAt(minute = 44, rideEnds = 10, fixMinutes = 30..44, earlier = 0..12))
        assertTrue(endsAt(minute = 45, rideEnds = 10, fixMinutes = 30..45, earlier = 0..12))
        assertTrue("no ride is that long", endsAt(minute = 70, rideEnds = 10, fixMinutes = 0..12))
    }

    @Test
    fun timeOfflineDoesNotCount() {
        val offline = offline(from = 12 * MINUTE, to = 20 * MINUTE)

        assertFalse(endsAt(minute = 34, rideEnds = 10, offline = listOf(offline)))
        assertTrue(endsAt(minute = 35, rideEnds = 10, offline = listOf(offline)))
    }

    @Test
    fun beingNextToAMovingVehicleDelaysTheEnd() {
        assertFalse(endsAt(minute = 40, rideEnds = 10, isNextToVehicle = true))
        assertTrue(endsAt(minute = 70, rideEnds = 10, isNextToVehicle = true))
    }

    @Test
    fun waitsAnHourForTheFirstRide() {
        assertFalse(endsAt(minute = 59, rideEnds = null))
        assertTrue(endsAt(minute = 60, rideEnds = null))
        assertFalse(endsAt(minute = 60, rideEnds = null, isNextToVehicle = true))
    }

    private fun endsAt(
        minute: Int,
        rideEnds: Int?,
        status: RideStatus = RideStatus.VERIFIED,
        fixMinutes: IntRange = 0..minute,
        earlier: IntRange = IntRange.EMPTY,
        offline: List<OfflinePeriod> = emptyList(),
        isNextToVehicle: Boolean = false,
    ): Boolean {
        val fixes = listOf(earlier, fixMinutes).filterNot(IntRange::isEmpty)
            .flatMap { fixes(it.first * MINUTE..it.last * MINUTE) { Spot(0.0) } }
        val stop = tram.sightings(60..60).single().trip!!.stops.first()
        val rides = listOfNotNull(rideEnds).map {
            MatchedRide(status, listOf(Ride(null, listOf(RideStop(stop, (it * MINUTE).toMillis())))))
        }
        return rideLog(fixes, emptyList(), minute * MINUTE, offline, isFinished = false).endsByItself(
            matches = RideMatches(rides, emptyList(), if (isNextToVehicle) setOf(tram.id) else emptySet()),
            startedAtMillis = 0.toMillis(),
        )
    }
}
