package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetroRideMatcherTest {
    private val matcher = RideMatcher(acceptsFakeLocations = false)
    private val line = stopsEvery(spacing = 1_200, count = 6, prefix = "M")
    private val train = metro(startSecond = 100, number = 1)
    private val end = 1_200

    /** The entrance is some way from the platform. */
    private fun entrance(station: Int) = line[station].spot.copy(north = 150.0)

    private fun metro(startSecond: Int, number: Int) = TestVehicle(
        stops = line,
        startSecond = startSecond,
        metersPerSecond = 15.0,
        mode = TransitMode.METRO,
        route = "M1",
        number = number,
    )

    private fun underground(from: Int, to: Int, goesIn: Int, comesOut: Int) =
        fixes(0..goesIn) { entrance(from) } + fixes(comesOut..end) { entrance(to) }

    @Test
    fun enteringAndLeavingStationsMatchesATrainThatFits() {
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = train.arrivesAt(4) + 90)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4"), result.singleRide().stopIds())
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun severalTrainsThatFitNeedNoQuestion() {
        val next = metro(startSecond = 220, number = 2)
        val coupled = metro(startSecond = 220, number = 3)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = next.arrivesAt(4) + 60)
        val sightings = train.sightings(0..end) + next.sightings(0..end) + coupled.sightings(0..end)

        val ride = matcher.match(rideLog(fixes, sightings, end)).singleRide()

        assertFalse(ride.isUndecided)
        assertEquals("HSL:trip-M1-220", ride.options.first().vehicle?.tripId)
    }

    @Test
    fun aTrainThatArrivesAfterThePlayerCameOutIsNotChosen() {
        val next = metro(startSecond = 250, number = 2)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = train.arrivesAt(4) + 130)
        val sightings = train.sightings(0..end) + next.sightings(0..end)

        val ride = matcher.match(rideLog(fixes, sightings, end)).singleRide()

        assertEquals("HSL:trip-M1-100", ride.options.first().vehicle?.tripId)
    }

    @Test
    fun wifiLocationsInStationsDoNotSplitTheRide() {
        fun near(station: Int, second: Int) = fixes(second..second) { line[station].spot.copy(north = 220.0) }
        val fixes = fixes(0..120) { entrance(1) } +
            near(2, train.arrivesAt(2) + 10) +
            near(3, train.arrivesAt(3) + 10) +
            fixes(train.arrivesAt(4) + 90..end) { entrance(4) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4"), result.singleRide().stopIds())
    }

    @Test
    fun aSignalGapWhileWalkingBetweenCloseStationsIsNotARide() {
        val close = stopsEvery(spacing = 500, count = 5, prefix = "M")
        (0..230 step 10).forEach { phase ->
            val trains = (0..5).map { index ->
                TestVehicle(
                    stops = close,
                    startSecond = phase + index * 240,
                    metersPerSecond = 15.0,
                    mode = TransitMode.METRO,
                    route = "M1",
                    number = index + 1,
                )
            }
            // The player passes M1 after 185 seconds and M2 after 570.
            val gaps = (235..320 step 40).flatMap { lost -> (450..525 step 25).map { found -> lost..found } }
            gaps.forEach { gap ->
                listOf(0.0, 30.0, 60.0).forEach { side ->
                    val fixes = fixes(0..770) { Spot(500 + (it - 185) * 1.3, north = side) }
                        .filter { it.atEpochMillis !in gap.first.toMillis()..gap.last.toMillis() }

                    val result = matcher.match(rideLog(fixes, trains.flatMap { it.sightings(0..1_000) }, 770))

                    assertEquals("phase $phase gap $gap side $side", emptyList<Any>(), result.rides)
                }
            }
        }
    }

    @Test
    fun aRideOfOneStopBetweenCloseStationsCounts() {
        val close = stopsEvery(spacing = 500, count = 5, prefix = "M")
        val train =
            TestVehicle(close, startSecond = 250, metersPerSecond = 15.0, mode = TransitMode.METRO, route = "M1")
        listOf(60, 120, 180).forEach { wait ->
            val goesIn = train.arrivesAt(1) - wait
            val fixes = fixes(0..goesIn) { Spot(500.0 - (goesIn - it) * 1.3, north = 60.0) } +
                fixes(train.arrivesAt(2) + 90..900) {
                    Spot(1_000.0 + (it - train.arrivesAt(2) - 90) * 1.3, north = 60.0)
                }

            val result = matcher.match(rideLog(fixes, train.sightings(0..900), 900))

            assertEquals("wait $wait", listOf("M1", "M2"), result.singleRide().stopIds())
        }
    }

    @Test
    fun noTrainAtTheRightTimeIsRejected() {
        val late = metro(startSecond = 700, number = 2)
        val fixes = underground(from = 1, to = 4, goesIn = 120, comesOut = 520)

        assertRejected(
            matcher.match(rideLog(fixes, late.sightings(0..end), end)),
            RideRejectionReason.NO_MATCHING_VEHICLE,
        )
    }

    @Test
    fun aRideThatSurfacesIsCountedFromTheUndergroundStation() {
        val surfaces = train.leaves(3) + 20
        val ride = train.passenger(1, 5)
        val fixes = fixes(0..120) { entrance(1) } + fixes(surfaces..end, at = ride)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M1", "M2", "M3", "M4", "M5"), result.singleRide().stopIds())
    }

    @Test
    fun aRideThatGoesUndergroundIsCountedToTheExitStation() {
        val dives = train.leaves(1) + 40
        val fixes = fixes(0..dives, at = train.passenger(0, 5)) +
            fixes(train.arrivesAt(4) + 90..end) { entrance(4) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M0", "M1", "M2", "M3", "M4"), result.singleRide().stopIds())
    }

    @Test
    fun aRideThatLosesTheSignalAtAStationKeepsTheStationWhereItStarted() = (0..20 step 5).forEach { wait ->
        val lost = train.arrivesAt(1) + wait
        val found = train.leaves(2) + 20
        val fixes = fixes(0..end, at = train.passenger(0, 2))
            .filter { it.atEpochMillis !in lost.toMillis()..found.toMillis() }

        val ride = matcher.match(rideLog(fixes, train.sightings(0..end), end)).singleRide()

        assertEquals("lost after $wait", listOf("M0", "M1", "M2"), ride.stopIds())
        assertEquals("lost after $wait", 1, ride.options.size)
    }

    @Test
    fun trainsAtTheEntryStationAreFollowedWhileThePlayerIsUnderground() {
        val now = train.leaves(2)

        val result = matcher.match(
            rideLog(fixes(0..120) { entrance(1) }, train.sightings(0..now), now, isFinished = false),
        )

        assertEquals(setOf(train.id), result.vehiclesToFollow)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    @Test
    fun walkingBetweenStationsAboveGroundIsNotARide() {
        val result = matcher.match(
            rideLog(fixes(0..end) { Spot(1_200.0 + it * 1.4, north = 60.0) }, train.sightings(0..end), end),
        )

        assertEquals(emptyList<Any>(), result.rides)
        assertEquals(emptyList<Any>(), result.rejected)
    }

    /** The phone keeps reporting [station] while the train is already on its way to the next one. */
    private fun stuckAt(station: Int, seconds: IntRange, accuracy: Float = 50f) =
        fixes(seconds, accuracy = accuracy) { line[station].spot }

    private fun onBoard(seconds: IntRange) = fixes(seconds, accuracy = 40f, at = train.passenger(0, 5))

    @Test
    fun staleLocationsInATunnelDoNotSplitTheRide() = listOf(0, 1, 2, 3).forEach { station ->
        val leaves = train.leaves(station)
        val fixes = onBoard(0..leaves + 4) +
            stuckAt(station, leaves + 30..leaves + 60) +
            onBoard(train.arrivesAt(station + 1)..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals("stuck at $station", (0..5).map { "M$it" }, result.singleRide().stopIds())
        assertEquals("stuck at $station", emptyList<Any>(), result.rejected)
    }

    @Test
    fun staleLocationsAfterSeveralStationsDoNotSplitTheRide() {
        val fixes = (0..4).flatMap { station ->
            val leaves = train.leaves(station)
            val from = if (station == 0) 0 else train.arrivesAt(station)
            onBoard(from..leaves + 4) + stuckAt(station, leaves + 30..leaves + 60)
        } + onBoard(train.arrivesAt(5)..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..5).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun theTrainIsFollowedWhileStaleLocationsLookLikeAnExit() {
        val leaves = train.leaves(2)
        val now = leaves + 60
        val fixes = onBoard(0..leaves + 4) + stuckAt(2, leaves + 30..now)

        val result = matcher.match(rideLog(fixes, train.sightings(0..now), now, isFinished = false))

        assertEquals(setOf(train.id), result.vehiclesToFollow)
    }

    @Test
    fun oneLocationAtTheNextStationDoesNotMoveTheExit() {
        val exit = train.arrivesAt(2)
        val next = train.arrivesAt(3) + 5
        val fixes = onBoard(0..exit) +
            stuckAt(2, exit + 5..next - 5) +
            stuckAt(3, next..next) +
            stuckAt(2, next + 5..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M0", "M1", "M2"), result.singleRide().stopIds())
    }

    @Test
    fun drivingAwayAndMeetingTheTrainAgainIsNotOneRide() {
        val leaves = train.leaves(1)
        val meets = train.arrivesAt(3)
        val fixes = fixes(0..end) { second ->
            val ride = train.passenger(0, 5)(second)
            if (second in leaves + 5..meets - 5) ride.copy(north = 800.0) else ride
        }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(emptyList<Any>(), result.rides.filter { "M1" in it.stopIds() && "M3" in it.stopIds() })
    }

    @Test
    fun oneLastLocationAtTheNextStationDoesNotMoveTheExit() {
        val exit = train.arrivesAt(2)
        val next = train.arrivesAt(3) + 5
        val fixes = onBoard(0..exit) + stuckAt(2, exit + 5..next - 5) + stuckAt(3, next..next)

        val result = matcher.match(rideLog(fixes, train.sightings(0..next + 5), next + 5))

        assertEquals(listOf("M0", "M1", "M2"), result.singleRide().stopIds())
    }

    @Test
    fun severalLocationsAtTheNextStationDoNotMoveTheExit() {
        val exit = train.arrivesAt(2)
        val next = train.arrivesAt(3) + 2
        listOf(0.0, 250.0, 400.0).forEach { walked ->
            val fixes = onBoard(0..exit) +
                fixes(exit + 5..next - 5, accuracy = 40f) { line[2].spot } +
                fixes(next..next + 15, accuracy = 40f) { line[3].spot } +
                fixes(next + 20..end, accuracy = 40f) { line[2].spot.copy(north = walked) }

            val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

            assertEquals("walked $walked", listOf("M0", "M1", "M2"), result.singleRide().stopIds())
        }
    }

    @Test
    fun onlyTheMetroIgnoresInaccurateLocationsAwayFromTheVehicle() {
        val tram = TestVehicle(line, startSecond = 100, metersPerSecond = 15.0)
        val leaves = tram.leaves(2)
        val boarded = fixes(0..leaves + 4, accuracy = 40f, at = tram.passenger(0, 5))
        val stale = stuckAt(2, leaves + 30..leaves + 60)
        val again = fixes(tram.arrivesAt(3)..end, accuracy = 40f, at = tram.passenger(0, 5))

        val whole = matcher.match(rideLog(boarded + stale + again, tram.sightings(0..end), end))
        val now = leaves + 60
        val ongoing = matcher.match(rideLog(boarded + stale, tram.sightings(0..now), now, isFinished = false))

        assertEquals(emptyList<Any>(), whole.rides.filter { "S1" in it.stopIds() && "M4" in it.stopIds() })
        assertEquals(emptyList<Any>(), whole.rides.filter { "M1" in it.stopIds() && "M4" in it.stopIds() })
        assertEquals(emptySet<Any>(), ongoing.vehiclesToFollow)
    }

    @Test
    fun theTrainIsFollowedForFiveMinutesAfterAnApparentExit() {
        val leaves = train.leaves(1)
        fun followedAfter(seconds: Int): Set<Any> {
            val now = leaves + 4 + seconds
            val fixes = onBoard(0..leaves + 4) + stuckAt(1, leaves + 40..now)
            val sightings = train.sightings(0..now)
            return matcher.match(rideLog(fixes, sightings, now, isFinished = false)).vehiclesToFollow
        }

        assertEquals(setOf(train.id), followedAfter(290))
        assertEquals(emptySet<Any>(), followedAfter(310))
    }

    @Test
    fun theTrainIsNotFollowedAfterAccurateLocationsAwayFromIt() {
        val leaves = train.leaves(2)
        val now = leaves + 60
        val fixes = onBoard(0..leaves + 4) + stuckAt(2, leaves + 30..now, accuracy = 10f)

        val result = matcher.match(rideLog(fixes, train.sightings(0..now), now, isFinished = false))

        assertEquals(emptySet<Any>(), result.vehiclesToFollow)
    }

    @Test
    fun locationsAccurateToThirtyMetersShowThatThePlayerLeft() {
        fun stopsWith(accuracy: Float): List<List<String>> {
            val leaves = train.leaves(2)
            val fixes = onBoard(0..leaves + 4) +
                stuckAt(2, leaves + 30..leaves + 60, accuracy) +
                onBoard(train.arrivesAt(3)..end)
            return matcher.match(rideLog(fixes, train.sightings(0..end), end)).rides.map { it.stopIds() }
        }

        assertEquals(listOf((0..5).map { "M$it" }), stopsWith(accuracy = 31f))
        assertEquals(emptyList<Any>(), stopsWith(accuracy = 30f).filter { "M1" in it && "M4" in it })
    }

    @Test
    fun locationsFarFromTheLineShowThatThePlayerLeftWhileTheTrainIsNotSeen() {
        val leaves = train.leaves(1)
        val meets = train.arrivesAt(4)
        val away: (Int) -> Spot = { train.spotAt(it).copy(north = 900.0) }
        val fixes = onBoard(0..leaves + 4) +
            stuckAt(1, leaves + 20..leaves + 35) +
            fixes(leaves + 60..meets - 5, at = away) +
            onBoard(meets..end)
        val sightings = train.sightings(0..leaves + 40) + train.sightings(meets..end)

        val result = matcher.match(rideLog(fixes, sightings, end))

        assertEquals(emptyList<Any>(), result.rides.filter { "M2" in it.stopIds() || "M3" in it.stopIds() })
    }

    @Test
    fun aJumpToTheLastStationDoesNotMoveTheExit() = listOf(10f, 40f).forEach { accuracy ->
        val exit = train.arrivesAt(4)
        val jump = train.arrivesAt(5) + 2
        val fixes = onBoard(0..exit) +
            stuckAt(4, exit + 5..jump - 5) +
            stuckAt(5, jump..jump + 15, accuracy = 40f) +
            stuckAt(4, jump + 20..end, accuracy)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals("accuracy $accuracy", (0..4).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun aJumpWhileWaitingIsNotARide() = listOf(1, 4).forEach { station ->
        val jump = train.arrivesAt(station + 1) + 2
        val fixes = stuckAt(station, 0..jump - 5) +
            stuckAt(station + 1, jump..jump + 15, accuracy = 40f) +
            stuckAt(station, jump + 20..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals("waiting at $station", emptyList<Any>(), result.rides)
    }

    @Test
    fun aJumpJustBeforeTheReportsStopDoesNotMoveTheExit() {
        val exit = train.arrivesAt(2)
        val jump = train.arrivesAt(3) + 2
        val fixes = onBoard(0..exit) +
            stuckAt(2, exit + 5..jump - 5) +
            stuckAt(3, jump..jump + 15, accuracy = 40f) +
            stuckAt(2, jump + 20..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..jump + 16), end))

        assertEquals(listOf("M0", "M1", "M2"), result.singleRide().stopIds())
    }

    @Test
    fun scatteredLocationsAtTheNextStationDoNotLoseTheRide() {
        val exit = train.arrivesAt(2)
        val jump = train.arrivesAt(3) - 8
        val fixes = onBoard(0..exit) +
            stuckAt(2, exit + 5..jump - 5) +
            fixes(jump..jump + 30, accuracy = 40f) { second ->
                line[3].spot.let { it.copy(east = it.east + if ((second - jump) / 5 % 2 == 0) -110 else 110) }
            } +
            stuckAt(2, jump + 35..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M0", "M1", "M2"), result.singleRide().stopIds())
    }

    @Test
    fun oldLocationsAroundTheExitDoNotLoseTheWholeRide() = listOf(10, 30, 60).forEach { seconds ->
        val leaves = train.leaves(1)
        val exit = train.arrivesAt(3)
        val fixes = onBoard(0..leaves + 4) +
            stuckAt(1, leaves + 20..exit - 30) +
            fixes(exit - 25..exit + 15, accuracy = 40f, at = train.passenger(0, 3)) +
            stuckAt(1, exit + 20..exit + 20 + seconds) +
            fixes(exit + 25 + seconds..end) { entrance(3) }

        val rides = matcher.match(rideLog(fixes, train.sightings(0..end), end)).rides

        assertEquals("$seconds s", listOf("M0", "M1"), rides.first().stopIds().take(2))
    }

    @Test
    fun anOldLocationAfterRidingOnDoesNotSplitTheRide() {
        val between = train.leaves(2) + 40
        val fixes = onBoard(0..train.leaves(1) + 4) +
            stuckAt(1, train.leaves(1) + 30..train.leaves(1) + 60) +
            onBoard(train.arrivesAt(2)..between) +
            stuckAt(1, between + 5..between + 35) +
            onBoard(between + 40..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..5).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun whatShowsThatThePlayerLeftTheTrain() {
        val leaves = train.leaves(1)
        fun isLeft(fixes: List<PlayerFix>, sightings: List<LiveVehicle>) =
            sightings.toTracks().single().wasLeftBetween(leaves.toMillis(), end.toMillis(), fixes)
        fun beside(north: Double, seconds: IntRange) = fixes(seconds) { train.spotAt(it).copy(north = north) }
        val seen = train.sightings(0..end)
        val notSeen = train.sightings(0..leaves)
        val later = leaves + 30..leaves + 60

        assertTrue("away from the train", isLeft(beside(900.0, later), seen))
        assertFalse("one stray location", isLeft(beside(900.0, later.first..later.first), seen))
        assertTrue("away from the line, train not seen", isLeft(beside(900.0, later), notSeen))
        assertFalse("near the line, train not seen", isLeft(beside(300.0, later), notSeen))

        // Between stations the tunnel can be far from the straight line.
        val inCurve = seen.map {
            it.copy(position = it.position.copy(latitude = Spot(0.0, 700.0).toGeoPoint().latitude))
        }
        assertFalse("near the train in a curve", isLeft(beside(950.0, later), inCurve))
    }

    @Test
    fun anOldLocationAfterGettingOffDoesNotSplitTheRide() {
        val exit = train.arrivesAt(4)
        val fixes = onBoard(0..train.leaves(1) + 4) +
            stuckAt(1, train.leaves(1) + 30..train.leaves(1) + 60) +
            onBoard(train.arrivesAt(2)..exit + 5) +
            stuckAt(1, exit + 10..exit + 40) +
            fixes(exit + 45..end) { entrance(4) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..4).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun losingTheTrainBetweenStationsKeepsTheEarlierRide() {
        val between = train.leaves(2) + 20..train.leaves(2) + 50
        val fixes = onBoard(0..train.leaves(1) + 4) +
            stuckAt(1, train.leaves(1) + 20..between.first - 5) +
            onBoard(between) +
            stuckAt(1, between.last + 5..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M0", "M1"), result.singleRide().stopIds())
    }

    @Test
    fun theWholeRideIsShownUntilItsExitIsCertain() {
        val leaves = train.leaves(1)
        val exit = train.arrivesAt(3)
        val now = exit + 40
        val fixes = onBoard(0..leaves + 4) +
            stuckAt(1, leaves + 20..exit - 30) +
            onBoard(exit - 25..exit + 15) +
            stuckAt(1, exit + 20..now)

        val ride = matcher.match(rideLog(fixes, train.sightings(0..now), now, isFinished = false)).singleRide()

        assertEquals(RideStatus.ONGOING, ride.status)
        assertEquals("M3", ride.stopIds().last())
    }

    /** Waiting at M3, while the phone reports [station] for some [seconds] around the train's stop there. */
    private fun waitingWithJumpTo(station: Int, seconds: IntRange, until: Int, isWrongFromTheStart: Boolean = false) =
        (if (isWrongFromTheStart) emptyList() else stuckAt(3, 0..train.arrivesAt(station) + seconds.first - 5)) +
            stuckAt(station, train.arrivesAt(station) + seconds.first..train.arrivesAt(station) + seconds.last, 40f) +
            stuckAt(3, train.arrivesAt(station) + seconds.last + 5..until)

    /** The wrong station, when it is reported, and whether that is what the journey starts with. */
    private val jumps = listOf(1, 2).flatMap { station ->
        listOf(2..2, 2..7, 2..17, -40..17).flatMap { seconds ->
            listOf(false, true).map { isFirst -> Triple(station, seconds, isFirst) }
        }
    }

    @Test
    fun aJumpToAnEarlierStationWhileWaitingIsNotARide() = jumps.forEach { (station, seconds, isFirst) ->
        val fixes = waitingWithJumpTo(station, seconds, until = end, isFirst)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals("M$station $seconds $isFirst", emptyList<Any>(), result.rides)
    }

    @Test
    fun aJumpToAnEarlierStationDoesNotMoveTheStart() = jumps.forEach { (station, seconds, isFirst) ->
        val boards = train.arrivesAt(3) + 5
        val fixes = waitingWithJumpTo(station, seconds, until = boards - 5, isFirst) + onBoard(boards..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals("M$station $seconds $isFirst", listOf("M3", "M4", "M5"), result.singleRide().stopIds())
    }

    @Test
    fun oldLocationsRightAfterBoardingDoNotMoveTheStart() {
        val fixes = stuckAt(0, 0..train.arrivesAt(2) - 5) + onBoard(train.arrivesAt(2)..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..5).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun theRideIsWholeWhenTheNextLocationIsAtADistantEntrance() {
        val exit = train.arrivesAt(3)
        val fixes = onBoard(0..train.leaves(1) + 4) +
            stuckAt(1, train.leaves(1) + 20..exit - 5) +
            onBoard(exit..exit + 15) +
            fixes(exit + 80..end, accuracy = 15f) { line[3].spot.copy(north = 190.0) }

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..3).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun aJumpThatLastsUntilTheTrainComesDoesNotMoveTheStart() {
        val boards = train.arrivesAt(3) + 5
        val fixes = stuckAt(3, 0..train.arrivesAt(2) - 5) +
            stuckAt(2, train.arrivesAt(2)..boards - 5, accuracy = 40f) +
            onBoard(boards..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals(listOf("M3", "M4", "M5"), result.singleRide().stopIds())
    }

    @Test
    fun aWrongLocationBeforeBoardingDoesNotCutTheRide() {
        val fixes = stuckAt(4, 0..train.arrivesAt(0)) +
            onBoard(train.arrivesAt(0) + 5..train.leaves(1) + 4) +
            stuckAt(1, train.leaves(1) + 20..train.arrivesAt(3) - 5) +
            onBoard(train.arrivesAt(3)..end)

        val result = matcher.match(rideLog(fixes, train.sightings(0..end), end))

        assertEquals((0..5).map { "M$it" }, result.singleRide().stopIds())
    }

    @Test
    fun aJumpToACloseStationDoesNotMoveTheExitWhenThePlayerWalksTowardsIt() = listOf(15, 45, 75, 120).forEach { pause ->
        val close = stopsEvery(spacing = 476, count = 6, prefix = "M")
        val metro = metroOn(close)
        val exit = metro.arrivesAt(2)
        val jump = metro.arrivesAt(3) + 12
        val afterExit = fixes(exit + 5..jump - 5, accuracy = 50f) { close[2].spot } +
            fixes(jump..jump + 10, accuracy = 40f) { close[3].spot } +
            fixes(jump + pause..end, accuracy = 40f) { close[2].spot.copy(east = close[2].spot.east + 206) }
        fun ridesWith(before: List<PlayerFix>) =
            matcher.match(rideLog(before + afterExit, metro.sightings(0..end), end)).rides.map { it.stopIds() }

        val riding = fixes(0..exit, accuracy = 40f, at = metro.passenger(0, 5))
        val waiting = fixes(0..exit, accuracy = 50f) { close[2].spot }

        assertEquals("$pause s", listOf(listOf("M0", "M1", "M2")), ridesWith(riding))
        assertEquals("$pause s", emptyList<Any>(), ridesWith(waiting))
    }

    private fun metroOn(stops: List<TestStop>) =
        TestVehicle(stops, startSecond = 100, metersPerSecond = 15.0, mode = TransitMode.METRO, route = "M1")

    @Test
    fun aWrongStationAfterAQuietPeriodIsNotTheStart() {
        val near = stopsEvery(spacing = 862, count = 6, prefix = "M")
        val metro = metroOn(near)
        val jump = metro.arrivesAt(2)
        val fixes = fixes(0..jump - 45, accuracy = 40f) { near[3].spot } +
            fixes(jump..metro.arrivesAt(3) - 5, accuracy = 40f) { near[2].spot } +
            fixes(metro.arrivesAt(3)..end, accuracy = 40f) { near[3].spot }

        val result = matcher.match(rideLog(fixes, metro.sightings(0..end), end))

        assertEquals(emptyList<Any>(), result.rides)
    }
}
