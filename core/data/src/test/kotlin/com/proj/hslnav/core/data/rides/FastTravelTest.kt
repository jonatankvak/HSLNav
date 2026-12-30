package com.proj.hslnav.core.data.rides

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastTravelTest {
    private fun lastFastTravel(accuracy: Float = 10f, at: (Int) -> Spot): Long? =
        rideLog(fixes(0..1_000, accuracy, at = at), emptyList(), endSecond = 1_000).lastFastTravelAtMillis()

    /** Drives for 100 seconds at each of the [starts], and stands still in between. */
    private fun drivingAt(vararg starts: Int): (Int) -> Spot = { second ->
        Spot(starts.sumOf { (second - it).coerceIn(0, 100) * 10.0 })
    }

    @Test
    fun theEndOfTheLatestTravelCounts() {
        val once = lastFastTravel(at = drivingAt(100))
        val twice = lastFastTravel(at = drivingAt(100, 600))

        // Speed is measured over 30 seconds, so the end is only known that exactly.
        assertTrue("$once", once in 200.toMillis()..230.toMillis())
        assertTrue("$twice", twice in 700.toMillis()..730.toMillis())
    }

    @Test
    fun walkingIsNotFastTravel() {
        assertNull(lastFastTravel { Spot(it * 1.4) })
    }

    @Test
    fun inaccurateFixesShowNoTravel() {
        assertNull(lastFastTravel(accuracy = 101f, at = drivingAt(100)))
    }

    @Test
    fun unorderedFixesStillFindFastTravel() {
        val shuffled = fixes(0..1_000, accuracy = 10f, at = drivingAt(100)).reversed()
        val end = rideLog(shuffled, emptyList(), endSecond = 1_000).lastFastTravelAtMillis()

        assertTrue("$end", end in 200.toMillis()..230.toMillis())
    }
}
