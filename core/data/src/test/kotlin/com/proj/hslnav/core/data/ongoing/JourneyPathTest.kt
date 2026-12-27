package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.fixes
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyPathTest {
    private val line = stopsEvery(spacing = 1_200, count = 6, prefix = "M")
    private val train =
        TestVehicle(line, startSecond = 100, metersPerSecond = 15.0, mode = TransitMode.METRO, route = "M1")
    private val end = train.leaves(5) + 100

    @Test
    fun aRideThroughATunnelFollowsTheTrain() {
        val onBoard = train.passenger(1, 4)
        val fixes = (1..3).flatMap { station ->
            val leaves = train.leaves(station)
            val from = if (station == 1) 0 else train.arrivesAt(station)
            fixes(from..leaves + 12, accuracy = 40f, at = onBoard) +
                fixes(leaves + 14..leaves + 26, accuracy = 45f) { line[station].spot }
        } + fixes(train.arrivesAt(4) - 20..end, accuracy = 20f, at = onBoard)
        val log = log(fixes, train.sightings(0..end))
        val rides = matchedRides(log)

        val path = log.toPath(rides)

        assertEquals(listOf("M1", "M2", "M3", "M4"), rides.single().options.single().stops.map { it.stop.location.id })
        assertNeverGoesBack(path)
        assertEquals(line[4].spot.toGeoPoint().longitude, path.last().position.longitude, 0.0005)
    }

    @Test
    fun walkingBeforeAndAfterTheRideIsPartOfThePath() {
        val exit = train.arrivesAt(4)
        val fixes = fixes(0..end) { second ->
            when {
                second < 60 -> Spot(1_200.0 - (60 - second) * 1.4)
                second > exit + 20 -> line[4].spot.copy(north = (second - exit - 20) * 1.4)
                else -> train.passenger(1, 4)(second)
            }
        }
        val log = log(fixes, train.sightings(0..end))

        val path = log.toPath(matchedRides(log))

        assertEquals(fixes.first().position, path.first().position)
        assertTrue(path.last().position.latitude > line[4].spot.copy(north = 100.0).toGeoPoint().latitude)
    }

    @Test
    fun withoutARideInaccurateImpossibleAndRepeatedLocationsAreLeftOut() {
        val walk = fixes(0..100) { Spot(it * 1.4) }
        val jump = PlayerFix(Spot(3_000.0).toGeoPoint(), 20f, 52.toMillis())
        val vague = PlayerFix(Spot(70.0, north = 90.0).toGeoPoint(), 100f, 53.toMillis())
        val standing = fixes(105..200) { Spot(140.0 + it % 2 * 5) }

        val path = log((walk + jump + vague + standing).sortedBy { it.atEpochMillis }, emptyList()).toPath(emptyList())

        assertTrue(path.none { it.position == jump.position || it.position == vague.position })
        assertTrue("${path.size}", path.size in 8..16)
        assertNeverGoesBack(path)
    }

    @Test
    fun ownLocationsFillInWhileTheVehicleIsNotReported() {
        val silent = train.leaves(2) + 5..train.arrivesAt(4) - 5
        val log = log(
            fixes(0..end, at = train.passenger(1, 4)),
            train.sightings(0..end).filter {
                it.positionAtEpochMillis !in
                    silent.first.toMillis()..silent.last.toMillis()
            },
        )

        val path = log.toPath(matchedRides(log))

        val inSilence = path.count { it.recordedAtEpochMillis in silent.first.toMillis()..silent.last.toMillis() }
        assertTrue("$inSilence", inSilence > 10)
        assertNeverGoesBack(path)
    }

    @Test
    fun nothingAfterTheEndIsDrawn() {
        val log = log(fixes(0..end, at = train.passenger(1, 4)), train.sightings(0..end))
        val until = train.arrivesAt(3).toMillis()

        assertTrue(log.toPath(matchedRides(log), untilMillis = until).all { it.recordedAtEpochMillis <= until })
    }

    private fun log(fixes: List<PlayerFix>, sightings: List<LiveVehicle>) =
        OngoingJourneyLog("live", 0.toMillis(), end.toMillis(), fixes, sightings)

    private fun matchedRides(log: OngoingJourneyLog): List<MatchedRide> =
        RideMatcher(acceptsFakeLocations = false).match(log.toRideLog(end.toMillis())).rides

    private fun assertNeverGoesBack(path: List<JourneyPathPoint>) {
        path.zipWithNext().forEach { (from, to) ->
            assertTrue("$from to $to", to.position.longitude >= from.position.longitude - 0.0002)
        }
    }
}
