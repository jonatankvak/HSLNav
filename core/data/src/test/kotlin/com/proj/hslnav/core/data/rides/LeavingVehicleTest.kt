package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RideStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeavingVehicleTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 8))
    private val boardedAt = tram.arrivesAt(1)
    private val now = tram.leaves(3) + 15

    /** Next to the tram, except at the seconds in [away], where the player is [meters] to the side of it. */
    private fun onBoardExcept(away: IntRange, meters: Double = 500.0, accuracy: Float = 10f): List<PlayerFix> =
        fixes(0..now, accuracy) { second ->
            tram.passenger(1, 7)(second).let { if (second in away) it.copy(north = meters) else it }
        }

    private fun List<PlayerFix>.leftAt(): Long? = leftVehicleAtMillis(tram.sightings(0..now), boardedAt.toMillis())

    @Test
    fun aPlayerOnBoardHasNotLeft() {
        assertNull(onBoardExcept(IntRange.EMPTY).leftAt())
    }

    @Test
    fun leavingIsTheLastTimeNextToTheVehicle() {
        assertEquals(195.toMillis(), onBoardExcept(200..now).leftAt())
    }

    @Test
    fun oneStrayFixIsNotEnoughButTwoAre() {
        val last = now - now % 5

        assertNull(onBoardExcept(last..last).leftAt())
        assertEquals((last - 10).toMillis(), onBoardExcept(last - 5..last).leftAt())
    }

    @Test
    fun strayFixesDoNotCountOnceThePlayerIsNextToTheVehicleAgain() {
        assertNull(onBoardExcept(180..200).leftAt())
    }

    @Test
    fun onlyTrustedFixesCount() {
        assertEquals(195.toMillis(), onBoardExcept(200..now, accuracy = 30f).leftAt())
        assertNull(onBoardExcept(200..now, accuracy = 31f).leftAt())
    }

    @Test
    fun fixesWhileTheVehicleIsNotSeenDoNotCount() {
        val seen = tram.sightings(0..185)

        assertNull(onBoardExcept(200..now).leftVehicleAtMillis(seen, boardedAt.toMillis()))
    }

    @Test
    fun aPlayerNeverSeenNextToTheVehicleLeftWhenBoarding() {
        assertEquals(boardedAt.toMillis(), onBoardExcept(0..now).leftAt())
    }

    /** The drawn path relies on this, because it must not drive off with the vehicle. */
    @Test
    fun leavingIsNoticedBeforeTheRideEnds() {
        val fixes = onBoardExcept(200..now, meters = 100.0)

        val rides = RideMatcher().match(rideLog(fixes, tram.sightings(0..now), now, isFinished = false)).rides

        assertEquals(RideStatus.ONGOING, rides.single().status)
        assertEquals(195.toMillis(), fixes.leftAt())
    }
}
