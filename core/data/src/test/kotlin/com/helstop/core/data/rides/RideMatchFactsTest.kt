package com.helstop.core.data.rides

import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.PlayerFix
import com.helstop.core.model.RideStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the matches say besides the rides: when the player left a vehicle, and when they last travelled fast. */
class RideMatchFactsTest {
    private val matcher = RideMatcher()
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 8))

    /** Soon after [away] starts, so that the ride still goes on. */
    private val now = tram.leaves(2) + 30
    private val away = tram.leaves(2)..now
    private val lastTogether = (away.first - 5).toMillis()

    /** Next to the tram, except at the seconds in [away], where the player is [meters] to the side of it. */
    private fun onBoardExcept(
        away: IntRange,
        until: Int = now,
        meters: Double = 500.0,
        accuracy: Float = 10f,
    ): List<PlayerFix> = fixes(0..until, accuracy) { second ->
        tram.passenger(1, 7)(second).let { if (second in away) it.copy(north = meters) else it }
    }

    private fun ongoingTram(
        fixes: List<PlayerFix>,
        until: Int = now,
        sightings: List<LiveVehicle> = tram.sightings(0..until),
    ): OngoingVehicle {
        val matches = matcher.match(rideLog(fixes, sightings, until, isFinished = false))
        assertEquals(RideStatus.ONGOING, matches.rides.single().status)
        return matches.ongoingVehicles.getValue(tram.id)
    }

    @Test
    fun aPlayerOnBoardHasNotLeft() {
        assertEquals(
            OngoingVehicle(now.toMillis(), null, isBetweenStops = true),
            ongoingTram(onBoardExcept(IntRange.EMPTY)),
        )
    }

    @Test
    fun leavingIsTheLastTimeNextToTheVehicle() {
        assertEquals(
            OngoingVehicle(now.toMillis(), lastTogether, isBetweenStops = false),
            ongoingTram(onBoardExcept(away)),
        )
    }

    @Test
    fun oneStrayFixIsNotEnoughButTwoAre() {
        val last = tram.leaves(3) + 15

        assertNull(ongoingTram(onBoardExcept(last..last, until = last), last).leftAtEpochMillis)
        assertEquals(
            (last - 10).toMillis(),
            ongoingTram(onBoardExcept(last - 5..last, until = last), last).leftAtEpochMillis,
        )
    }

    @Test
    fun strayFixesDoNotCountOnceThePlayerIsNextToTheVehicleAgain() {
        assertNull(ongoingTram(onBoardExcept(away.first - 20..away.first)).leftAtEpochMillis)
    }

    @Test
    fun onlyTrustedFixesCount() {
        assertEquals(lastTogether, ongoingTram(onBoardExcept(away, accuracy = 30f)).leftAtEpochMillis)
        assertNull(ongoingTram(onBoardExcept(away, accuracy = 31f)).leftAtEpochMillis)
    }

    @Test
    fun fixesWhileTheVehicleIsNotSeenDoNotCount() {
        val lastSeen = away.first - 15

        val vehicle = ongoingTram(onBoardExcept(away), sightings = tram.sightings(0..lastSeen))

        assertEquals(OngoingVehicle(lastSeen.toMillis(), null, isBetweenStops = false), vehicle)
    }

    @Test
    fun aPlayerNeverSeenAccuratelyNextToTheVehicleLeftWhenBoarding() {
        val fixes = onBoardExcept(away).map {
            if (it.atEpochMillis <= lastTogether) it.copy(accuracyMeters = 40f) else it
        }

        assertEquals(tram.arrivesAt(1).toMillis(), ongoingTram(fixes).leftAtEpochMillis)
    }

    /** Too close to the vehicle to prove an exit. The path relies on this, because it must not drive off. */
    @Test
    fun leavingIsNoticedBeforeTheRideEnds() {
        assertEquals(lastTogether, ongoingTram(onBoardExcept(away, meters = 100.0)).leftAtEpochMillis)
    }

    @Test
    fun everyVehicleThatCanBeTheRightOneIsKnown() {
        val coupled = TestVehicle(tram.stops, number = 2)
        val matches = matcher.match(
            rideLog(onBoardExcept(away), tram.sightings(0..now) + coupled.sightings(0..now), now, isFinished = false),
        )

        assertEquals(2, matches.rides.single().options.size)
        assertEquals(setOf(tram.id, coupled.id), matches.ongoingVehicles.keys)
    }

    @Test
    fun aRideThatIsOverHasNoOngoingVehicle() {
        val end = tram.arrivesAt(4) + 200
        val matches = matcher.match(
            rideLog(fixes(0..end, at = tram.passenger(1, 4)), tram.sightings(0..end), end, isFinished = false),
        )

        assertEquals(RideStatus.VERIFIED, matches.rides.single().status)
        assertEquals(emptyMap<Any, Any>(), matches.ongoingVehicles)
    }

    private fun lastFastTravel(fixes: List<PlayerFix>, sightings: List<LiveVehicle> = emptyList()): Long? =
        matcher.match(rideLog(fixes, sightings, endSecond = 1_000, isFinished = false)).lastFastTravelAtEpochMillis

    /** Drives for 100 seconds at each of the [starts], and stands still in between. */
    private fun drivingAt(vararg starts: Int): (Int) -> Spot = { second ->
        Spot(starts.sumOf { (second - it).coerceIn(0, 100) * 10.0 })
    }

    /** Speed is measured over 30 seconds, so the end is only known that exactly. */
    private fun assertEndsAt(second: Int, actual: Long?) =
        assertTrue("$actual", actual != null && actual in second.toMillis()..(second + 30).toMillis())

    @Test
    fun theEndOfTheLatestFastTravelCounts() {
        assertEndsAt(200, lastFastTravel(fixes(0..1_000, at = drivingAt(100))))
        assertEndsAt(700, lastFastTravel(fixes(0..1_000, at = drivingAt(100, 600))))
    }

    @Test
    fun aRideIsFastTravelToo() {
        val fixes = fixes(0..1_000, at = tram.passenger(1, 4))

        assertEndsAt(tram.arrivesAt(4), lastFastTravel(fixes, tram.sightings(0..1_000)))
    }

    @Test
    fun walkingIsNotFastTravel() {
        assertNull(lastFastTravel(fixes(0..1_000) { Spot(it * 1.4) }))
    }

    @Test
    fun inaccurateFixesShowNoFastTravel() {
        assertEndsAt(200, lastFastTravel(fixes(0..1_000, accuracy = 100f, at = drivingAt(100))))
        assertNull(lastFastTravel(fixes(0..1_000, accuracy = 101f, at = drivingAt(100))))
    }

    @Test
    fun unorderedFixesStillShowFastTravel() {
        assertEndsAt(200, lastFastTravel(fixes(0..1_000, at = drivingAt(100)).reversed()))
    }

    @Test
    fun fakeLocationsStillShowFastTravel() {
        assertEndsAt(200, lastFastTravel(fixes(0..1_000, isFake = true, at = drivingAt(100))))
    }
}
