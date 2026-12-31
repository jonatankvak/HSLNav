package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.fixes
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.rideLog
import com.proj.hslnav.core.data.rides.rideMatches
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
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
        val matches = match(log)

        val path = log.toPath(matches)

        val option = matches.rides.single().options.single()
        assertEquals(listOf("M1", "M2", "M3", "M4"), option.stops.map { it.stop.location.id })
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

        val path = log.toPath(match(log))

        assertEquals(fixes.first().position, path.first().position)
        assertTrue(path.last().position.latitude > line[4].spot.copy(north = 100.0).toGeoPoint().latitude)
    }

    @Test
    fun withoutARideInaccurateImpossibleAndRepeatedLocationsAreLeftOut() {
        val walk = fixes(0..100) { Spot(it * 1.4) }
        val jump = PlayerFix(Spot(3_000.0).toGeoPoint(), 20f, 52.toMillis())
        val vague = PlayerFix(Spot(70.0, north = 90.0).toGeoPoint(), 100f, 53.toMillis())
        val standing = fixes(105..200) { Spot(140.0 + it % 2 * 5) }

        val log = log((walk + jump + vague + standing).sortedBy { it.atEpochMillis }, emptyList())
        val path = log.toPath(matches = null)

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

        val path = log.toPath(match(log))

        val inSilence = path.count { it.recordedAtEpochMillis in silent.first.toMillis()..silent.last.toMillis() }
        assertTrue("$inSilence", inSilence > 10)
        assertNeverGoesBack(path)
    }

    @Test
    fun nothingAfterTheEndIsDrawn() {
        val log = log(fixes(0..end, at = train.passenger(1, 4)), train.sightings(0..end))
        val until = train.arrivesAt(3).toMillis()

        assertTrue(log.toPath(match(log), untilMillis = until).all { it.recordedAtEpochMillis <= until })
    }

    @Test
    fun aWrongLocationWhileStandingStillIsLeftOut() = listOf(200, 1_000, 5_000).forEach { meters ->
        listOf(1, 3).forEach { count ->
            val wrong = 200 until 200 + count * 5
            val fixes = fixes(0..600) { Spot(if (it in wrong) meters.toDouble() else 0.0) }

            val path = log(fixes, emptyList()).toPath(matches = null)

            assertEquals("$count at $meters m", listOf(fixes.first().position), path.map { it.position })
        }
    }

    @Test
    fun theRightLocationsAfterAWrongOneAreKept() {
        val fixes = fixes(0..600) { Spot(if (it == 200) 1_000.0 else maxOf(0, it - 200) * 1.4) }

        val path = log(fixes, emptyList()).toPath(matches = null)

        assertNeverGoesBack(path)
        assertTrue(path.count { it.recordedAtEpochMillis in 205.toMillis()..260.toMillis() } > 3)
    }

    @Test
    fun aWrongStartIsLeftOut() = listOf(1, 3).forEach { count ->
        val fixes = fixes(0..300) { if (it < count * 5) Spot(-3_000.0) else Spot(it * 1.4) }

        val path = log(fixes, emptyList()).toPath(matches = null)

        assertEquals("$count wrong", (count * 5).toMillis(), path.first().recordedAtEpochMillis)
    }

    @Test
    fun aRightStartIsKeptWhenTheNextLocationsAreWrong() {
        val fixes = fixes(0..300) { if (it in 15..20) Spot(3_000.0) else Spot(it * 1.4) }

        val path = log(fixes, emptyList()).toPath(matches = null)

        assertEquals(fixes.first().atEpochMillis, path.first().recordedAtEpochMillis)
        assertNeverGoesBack(path)
        assertTrue(path.all { it.position.longitude < Spot(1_000.0).toGeoPoint().longitude })
    }

    @Test
    fun aFastRideOnAnUnknownVehicleIsDrawn() {
        val fixes = fixes(0..300, accuracy = 20f) { Spot(it * 40.0) }

        assertEquals(fixes.size, log(fixes, emptyList()).toPath(matches = null).size)
    }

    @Test
    fun anOldLocationAfterTheRideIsLeftOut() = listOf(20, 30, 40).forEach { delay ->
        val exit = train.arrivesAt(4)
        val fixes = fixes(0..end) { second ->
            if (second in exit + delay until exit + delay + 5) line[3].spot else train.passenger(1, 4)(second)
        }
        val log = log(fixes, train.sightings(0..end))

        assertNeverGoesBack(log.toPath(match(log)))
    }

    @Test
    fun oneWrongVehicleReportIsLeftOut() {
        val wrongAt = (train.leaves(2) + 30).toMillis()
        val sightings = train.sightings(0..end).map {
            if (it.positionAtEpochMillis == wrongAt) it.copy(position = Spot(-3_000.0).toGeoPoint()) else it
        }
        val log = log(fixes(0..end, at = train.passenger(1, 4)), sightings)

        assertNeverGoesBack(log.toPath(match(log)))
    }

    @Test
    fun aWaitingVehicleAddsNoRepeatedPoints() {
        val log = log(fixes(0..end, at = train.passenger(1, 4)), train.sightings(0..end))

        val path = log.toPath(match(log))

        assertTrue(path.zipWithNext().none { (from, to) -> from.position == to.position })
    }

    @Test
    fun theLivePathStopsWithThePlayerWhenTheyGetOff() {
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
        val exit = tram.arrivesAt(4)
        val furthest = tram.stops[4].spot.copy(east = 4 * 400 + 120.0).toGeoPoint().longitude
        (exit + 20..exit + 80 step 5).forEach { now ->
            val log = rideLog(
                fixes = fixes(0..now, at = tram.passenger(1, 4)),
                sightings = tram.sightings(0..now),
                endSecond = now,
                isFinished = false,
            )
            val matches = match(log)

            val path = log.toPath(matches)

            assertTrue("after ${now - exit} s", path.all { it.position.longitude <= furthest })
        }
    }

    @Test
    fun theLivePathLeavesTheVehicleWhileTheExitIsStillUncertain() {
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
        val left = tram.leaves(3) + 5
        val now = left + 15
        val log = rideLog(
            fixes = fixes(0..now) { second ->
                tram.passenger(1, 11)(second).let { if (second >= left) it.copy(north = 100.0) else it }
            },
            sightings = tram.sightings(0..now),
            endSecond = now,
            isFinished = false,
        )
        val matches = match(log)

        val path = log.toPath(matches)

        assertEquals(RideStatus.ONGOING, matches.rides.single().status)
        val ownPositions = log.fixes.mapTo(hashSetOf()) { it.position }
        val afterLeaving = path.filter { it.recordedAtEpochMillis >= left.toMillis() }
        assertTrue(afterLeaving.isNotEmpty() && afterLeaving.all { it.position in ownPositions })
    }

    /** Locations and vehicle positions keep arriving between two matches, and while a slow one still runs. */
    @Test
    fun theLivePathNeverDrivesOnWithoutThePlayerBeforeTheNextMatch() {
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
        val left = tram.leaves(3) + 5
        fun logAt(now: Int) = rideLog(
            fixes = fixes(0..now) { second -> if (second < left) tram.passenger(1, 11)(second) else tram.spotAt(left) },
            sightings = tram.sightings(0..now),
            endSecond = now,
            isFinished = false,
        )
        val matches = match(logAt(left))
        assertEquals(null, matches.ongoingVehicles.getValue(tram.id).leftAtEpochMillis)

        (left..left + 60).forEach { now ->
            val path = logAt(now).toPath(matches)

            val furthest = tram.spotAt(left).toGeoPoint().longitude
            assertTrue("after ${now - left} s", path.all { it.position.longitude <= furthest + 1e-9 })
        }
    }

    @Test
    fun theLivePathGoesOnWhileThePlayerIsOnBoard() {
        val now = train.leaves(3) + 30
        val log = rideLog(
            fixes = fixes(0..now, at = train.passenger(1, 5)),
            sightings = train.sightings(0..now),
            endSecond = now,
            isFinished = false,
        )
        val matches = match(log)

        assertEquals(train.spotAt(now).toGeoPoint(), log.toPath(matches).last().position)
    }

    @Test
    fun ownLocationsAreUsedUntilTheVehicleIsCertain() {
        val fixes = fixes(0..end) { train.passenger(1, 4)(it).copy(north = 30.0) }
        val log = log(fixes, train.sightings(0..end))
        val ride = match(log).rides.single()
        val option = ride.options.single()
        val other = Ride(option.vehicle?.copy(id = LiveVehicleId(40, 99)), option.stops.dropLast(1))

        val undecided = log.toPath(rideMatches(ride.copy(options = listOf(option, other))))
        val answered = log.toPath(rideMatches(ride))

        val inTunnel = train.leaves(2).toMillis()..train.arrivesAt(3).toMillis()
        val ownPositions = fixes.mapTo(hashSetOf()) { it.position }
        assertTrue(undecided.isNotEmpty() && undecided.all { it.position in ownPositions })
        assertTrue(answered.filter { it.recordedAtEpochMillis in inTunnel }.none { it.position in ownPositions })
    }

    @Test
    fun theBestMatchIsFollowedWhenAnotherVehicleHasTheSameStops() {
        val fixes = fixes(0..end) { train.passenger(1, 4)(it).copy(north = 30.0) }
        val log = log(fixes, train.sightings(0..end))
        val ride = match(log).rides.single()
        val option = ride.options.single()
        val coupledUnit = option.copy(vehicle = option.vehicle?.copy(id = LiveVehicleId(40, 99)))

        val path = log.toPath(rideMatches(ride.copy(options = listOf(option, coupledUnit))))

        assertEquals(log.toPath(rideMatches(ride)), path)
        val ownPositions = fixes.mapTo(hashSetOf()) { it.position }
        val inTunnel = train.leaves(2).toMillis()..train.arrivesAt(3).toMillis()
        assertTrue(path.filter { it.recordedAtEpochMillis in inTunnel }.none { it.position in ownPositions })
    }

    @Test
    fun twoRidesAndTheWalkBetweenThemAreOnePath() {
        val north = stopsEvery(spacing = 1_200, count = 6, prefix = "N", north = 300.0)
        val next = TestVehicle(
            stops = north.drop(3),
            startSecond = train.arrivesAt(3) + 300,
            metersPerSecond = 15.0,
            mode = TransitMode.METRO,
            route = "M2",
            number = 2,
        )
        val walk = train.arrivesAt(3) + 20
        val last = next.arrivesAt(2) + 100
        val fixes = fixes(0..last) { second ->
            when {
                second < walk -> train.passenger(1, 3)(second)
                second < next.leaves(0) ->
                    line[3].spot.copy(north = minOf(300.0, (second - walk) * 1.4))
                else -> next.passenger(0, 2)(second)
            }
        }
        val log = rideLog(
            fixes = fixes,
            sightings = train.sightings(0..last) + next.sightings(0..last),
            endSecond = last,
        )
        val matches = match(log)

        val path = log.toPath(matches)

        assertEquals(listOf("M1", "M2"), matches.rides.map { it.options.single().vehicle?.routeName })
        assertNeverGoesBack(path)
        val walked = path.filter { it.recordedAtEpochMillis in (walk + 20).toMillis()..(walk + 200).toMillis() }
        assertTrue("${walked.size}", walked.size > 5)
        assertEquals(north[5].spot.toGeoPoint().longitude, path.last().position.longitude, 0.0005)
    }

    @Test
    fun theVehicleIsNotFollowedBeforeItReachesTheBoardingStop() {
        val log = log(fixes(0..end, at = train.passenger(1, 4)), train.sightings(0..end))
        val ride = match(log).rides.single()
        val option = ride.options.single()
        val tooEarly = option.boardingStop.copy(visitedAtEpochMillis = (train.arrivesAt(1) - 60).toMillis())
        val matches = rideMatches(
            ride.copy(options = listOf(option.copy(stops = listOf(tooEarly) + option.stops.drop(1)))),
        )

        val path = log.toPath(matches)

        assertTrue(path.all { it.position.longitude >= line[1].spot.toGeoPoint().longitude - 0.0005 })
    }

    @Test
    fun aFinishedJourneyEndsAtItsEndWhileTheRideIsStillOpen() {
        val finish = train.leaves(3) + 20
        val log = rideLog(
            fixes = fixes(0..finish, at = train.passenger(1, 5)),
            sightings = train.sightings(0..end),
            endSecond = finish,
            isFinished = false,
        )
        val matches = match(log)

        val path = log.toPath(matches, untilMillis = finish.toMillis())

        assertTrue(path.all { it.recordedAtEpochMillis <= finish.toMillis() })
    }

    @Test
    fun noLocationOrOnlyOneIsNoProblem() {
        val one = fixes(10..10) { Spot(5.0) }

        assertEquals(emptyList<Any>(), log(emptyList(), emptyList()).toPath(matches = null))
        assertEquals(one.map { it.position }, log(one, emptyList()).toPath(matches = null).map { it.position })
    }

    private fun log(fixes: List<PlayerFix>, sightings: List<LiveVehicle>) =
        rideLog(fixes, sightings, endSecond = end)

    private fun match(log: RideLog): RideMatches = RideMatcher().match(log)

    private fun RideLog.toPath(matches: RideMatches?) =
        toPath(matches, untilMillis = if (isFinished) nowEpochMillis else Long.MAX_VALUE)

    private fun assertNeverGoesBack(path: List<JourneyPathPoint>) {
        path.zipWithNext().forEach { (from, to) ->
            assertTrue("$from to $to", to.position.longitude >= from.position.longitude - 0.0002)
        }
    }

    @Test
    fun wrongLocationsWhileMovingFastAreLeftOut() {
        listOf(
            Triple(15.0, 5, 240.0),
            Triple(12.0, 10, 400.0),
            Triple(25.0, 5, 1_000.0),
        ).forEach { (speed, every, side) ->
            (1..3).forEach { count ->
                val wrong = 100 until 100 + count * every
                val fixes = fixes(0..300, every = every) { Spot(it * speed, north = if (it in wrong) side else 0.0) }

                val path = log(fixes, emptyList()).toPath(matches = null)

                assertEquals("$count at $speed m/s", fixes.size - count, path.size)
                assertTrue(path.all { it.position.latitude == fixes.first().position.latitude })
            }
        }
    }

    @Test
    fun anOldLocationDoesNotDeleteTheWayBeforeIt() {
        listOf(Triple(25.0, 5, 45), Triple(14.0, 10, 30)).forEach { (speed, every, age) ->
            val fixes = fixes(0..300, every = every) { Spot((if (it == 60) it - age else it) * speed) }

            val path = log(fixes, emptyList()).toPath(matches = null)

            assertEquals("$speed m/s", fixes.size - 1, path.size)
            assertNeverGoesBack(path)
        }
    }

    @Test
    fun turningBackIsNotStray() = listOf(1.4, 8.0, 14.0, 17.0).forEach { speed ->
        val fixes = fixes(0..300, every = 10) { Spot((if (it <= 150) it else 300 - it) * speed) }

        assertTrue("$speed m/s", log(fixes, emptyList()).toPath(matches = null).size >= fixes.size - 1)
    }

    @Test
    fun aFastTrainWithFewLocationsIsDrawn() {
        val fixes = fixes(0..600, every = 30) { Spot(it * 44.0) }

        assertEquals(fixes.size, log(fixes, emptyList()).toPath(matches = null).size)
    }

    @Test
    fun theRightStartIsKeptWhenALongerWrongPartFollows() {
        val fixes = fixes(0..300) { if (it in 25..60) Spot(3_000.0) else Spot(it * 1.4) }

        val path = log(fixes, emptyList()).toPath(matches = null)

        assertEquals(fixes.first().atEpochMillis, path.first().recordedAtEpochMillis)
        assertNeverGoesBack(path)
        assertTrue(path.all { it.position.longitude < Spot(1_000.0).toGeoPoint().longitude })
    }

    @Test
    fun aWrongLocationBeforeOrAfterAPauseIsLeftOut() {
        val wrongFirst = fixes(0..0) { Spot(3_000.0) } + fixes(35..300) { Spot(it * 1.4) }
        val wrongAfterPause = fixes(0..60) { Spot(it * 1.4) } +
            fixes(180..180) { Spot(3_000.0) } +
            fixes(185..300) { Spot(it * 1.4) }

        listOf(wrongFirst, wrongAfterPause).forEach { fixes ->
            val path = log(fixes, emptyList()).toPath(matches = null)

            assertTrue(path.size > 10)
            assertTrue(path.all { it.position.longitude < Spot(1_000.0).toGeoPoint().longitude })
        }
    }

    @Test
    fun anOldLocationWhileTheVehicleIsSilentIsLeftOut() {
        val silent = train.leaves(2) + 5..train.arrivesAt(3) + 15
        val old = silent.first + 45
        val fixes = fixes(0..end) { if (it in old until old + 5) line[1].spot else train.passenger(1, 4)(it) }
        val sightings = train.sightings(0..end).filter {
            it.positionAtEpochMillis !in silent.first.toMillis()..silent.last.toMillis()
        }
        val log = log(fixes, sightings)

        assertNeverGoesBack(log.toPath(match(log)))
    }

    @Test
    fun theVehicleIsNotFollowedPastTheExitStop() {
        val log = log(fixes(0..end, at = train.passenger(1, 4)), train.sightings(0..end))
        val ride = match(log).rides.single()
        val option = ride.options.single()
        val tooLate = option.exitStop.copy(visitedAtEpochMillis = (train.leaves(4) + 20).toMillis())
        val matches = rideMatches(ride.copy(options = listOf(option.copy(stops = option.stops.dropLast(1) + tooLate))))

        val path = log.toPath(matches)

        assertTrue(path.all { it.position.longitude <= line[4].spot.toGeoPoint().longitude + 0.0005 })
    }

    @Test
    fun aFastTripThereAndBackIsNotStrayWhenThePlayerStaysAWhile() {
        val fixes = fixes(0..300, every = 10) {
            when {
                it <= 100 -> Spot(it * 35.0)
                it <= 190 -> Spot(3_800.0)
                else -> Spot((300 - it) * 35.0)
            }
        }

        val path = log(fixes, emptyList()).toPath(matches = null)

        assertTrue(path.any { it.position.longitude > Spot(3_700.0).toGeoPoint().longitude })
    }

    @Test
    fun certainPlacesAreAlwaysKept() {
        fun steps(isCertain: Boolean) = (0..20).map { index ->
            PathStep(
                position = Spot(if (index in 9..10) 900.0 else index * 10.0).toGeoPoint(),
                atEpochMillis = index * 5_000L,
                accuracyMeters = 10f,
                isCertain = isCertain && index in 9..10,
            )
        }

        assertEquals(2, steps(isCertain = true).withoutStrayPlaces().count(PathStep::isCertain))
        assertEquals(19, steps(isCertain = false).withoutStrayPlaces().size)
    }

    @Test
    fun repeatedOldLocationsDoNotDeleteTheWayBeforeThem() {
        for (speed in listOf(11.0, 14.0, 18.0, 22.0, 33.0)) {
            for (every in listOf(3, 5)) {
                for (count in 1..6) {
                    val repeats = 90 until 90 + count * every
                    val fixes = fixes(0..300, every = every) { Spot((if (it in repeats) 60 else it) * speed) }

                    val path = log(fixes, emptyList()).toPath(matches = null)

                    val name = "$count at $speed m/s every $every s"
                    assertNeverGoesBack(path)
                    assertTrue(name, path.count { it.recordedAtEpochMillis < 90.toMillis() } >= 90 / every - 1)
                    assertTrue(name, path.size >= fixes.size - count - 1)
                }
            }
        }
    }

    @Test
    fun aStationTheSilentTrainLeftIsNotDrawnAgain() {
        val slow = TestVehicle(line, startSecond = 100, metersPerSecond = 8.0, mode = TransitMode.METRO, route = "M1")
        val finish = slow.leaves(5) + 100
        val silent = slow.leaves(2) + 30..slow.arrivesAt(3) - 10
        val old = slow.leaves(2) + 15..slow.arrivesAt(3) - 20
        val onBoard = slow.passenger(1, 4)
        val fixes = fixes(0..finish, accuracy = 30f) { if (it in old) line[2].spot else onBoard(it) }
        val sightings = slow.sightings(0..finish).filter {
            it.positionAtEpochMillis !in silent.first.toMillis()..silent.last.toMillis()
        }
        val log = rideLog(fixes, sightings, endSecond = finish)
        val matches = match(log)
        val live = rideLog(
            fixes = fixes.filter { it.atEpochMillis <= (silent.last - 15).toMillis() },
            sightings = sightings.filter { it.positionAtEpochMillis <= silent.last.toMillis() },
            endSecond = silent.last,
            isFinished = false,
        )

        assertTrue(old.last - old.first > 60)
        assertEquals(4, matches.rides.single().options.single().stops.size)
        assertNeverGoesBack(log.toPath(matches))
        val liveMatches = match(live.copy(nowEpochMillis = (silent.last - 15).toMillis()))
        assertEquals(RideStatus.ONGOING, liveMatches.rides.single().status)
        assertNeverGoesBack(live.toPath(liveMatches))
    }

    @Test
    fun walkingBackAlongTheLineAfterTheRideIsDrawn() {
        val exit = train.leaves(4)
        val fixes = fixes(0..exit, at = train.passenger(1, 4)) +
            fixes(exit + 5..exit + 150) { line[4].spot.copy(east = line[4].spot.east - (it - exit) * 1.4) }
        val log = log(fixes, train.sightings(0..exit + 150))

        val path = log.toPath(match(log))

        assertEquals(fixes.last().position.longitude, path.last().position.longitude, 0.0005)
    }

    @Test
    fun aStationIsNotDrawnAgainWhenTheTrainStaysSilentUntilTheExit() {
        val slow = TestVehicle(line, startSecond = 100, metersPerSecond = 8.0, mode = TransitMode.METRO, route = "M1")
        val finish = slow.leaves(4) + 200
        val old = slow.leaves(2) + 15..slow.arrivesAt(3) - 20
        val onBoard = slow.passenger(1, 4)
        val fixes = fixes(0..finish, accuracy = 30f) { if (it in old) line[2].spot else onBoard(it) }
        val sightings = slow.sightings(0..slow.leaves(2) + 30)
        val seen = rideLog(fixes(0..finish, at = onBoard), slow.sightings(0..finish), endSecond = finish)
        val matches = match(seen)

        val path = rideLog(fixes, sightings, endSecond = finish).toPath(matches)

        assertEquals(RideStatus.VERIFIED, matches.rides.single().status)
        assertNeverGoesBack(path)
        assertEquals(line[4].spot.toGeoPoint().longitude, path.last().position.longitude, 0.0005)
    }

    @Test
    fun repeatedOldLocationsAfterATurnDeleteFewRightOnes() {
        fun way(second: Int) = if (second <= 80) Spot(second * 19.0) else Spot(80 * 19.0, north = (second - 80) * 19.0)
        val old = 90..111
        val fixes = fixes(0..300, every = 5) { way(if (it in old) 70 else it) }

        val times = log(fixes, emptyList()).toPath(matches = null).map { it.recordedAtEpochMillis }

        val right = (0..300 step 5).filter { it !in old }
        assertTrue(right.count { it.toMillis() !in times } <= 2)
    }
}
