package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.withPositionsOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyDiagnosticsTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val onTram = tram.passenger(boarding = 1, exit = 4)

    @Test
    fun aJourneyLogsItsStepsOnceAndInOrder() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        world.start()
        world.goTo(tram.arrivesAt(4) + 120)
        world.finish()

        val events = world.diagnostics.events
        val journey = world.journeys.savedJourneys.single()
        assertEquals("journey_started", events.first().name)
        assertEquals(
            DiagnosticEvent.JourneyEnded(checkNotNull(world.journey).id, rideCount = 1, stopCount = 4, emptyList()),
            events.last(),
        )
        assertEquals(1, events.filterIsInstance<DiagnosticEvent.JourneyFinished>().size)
        assertTrue(world.diagnostics.failures.isEmpty())

        // Matching ran about every five seconds, but only its changes are worth a line.
        val matched = events.filterIsInstance<DiagnosticEvent.RidesMatched>()
        assertTrue("${matched.size} lines", matched.size in 2..10)
        assertEquals("VERIFIED" to "TRAM", matched.last().rides.single() to matched.last().modes.single())

        assertFalse(journey.visitedStops.isEmpty())
        val logged = events.joinToString { "${it.name} ${it.attributes}" }
        val places = journey.visitedStops.flatMap { listOf(it.stopId, it.stopName) } +
            journey.rides.mapNotNull { it.vehicle?.routeId } + journey.title
        places.forEach { assertFalse("$it in $logged", Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(logged)) }
    }

    @Test
    fun aVehicleThatIsOnlyBehindIsLoggedAsUndecidedOnceTheRideIsOver() = runTest {
        // Runs along with the tram, but does not stop on the way.
        val express = TestVehicle(
            stops = listOf(tram.stops[1], tram.stops[4]),
            startSecond = tram.arrivesAt(1),
            metersPerSecond = 1_200.0 / (tram.arrivesAt(4) - tram.leaves(1)),
            route = "10",
            number = 2,
        )
        val world = OngoingJourneyWorld(
            test = this,
            sightings = { tram.sightings(it..it) + express.withPositionsOf(tram, it..it) },
            player = onTram,
        )
        world.start()
        world.goTo(tram.leaves(3) + 10)
        assertEquals("both are possible", 2, world.journey?.rides?.single()?.options?.size)
        assertEquals(0, world.lastMatched().undecidedCount)

        world.goTo(tram.arrivesAt(4) + 120)

        assertEquals(1, world.lastMatched().undecidedCount)
    }

    @Test
    fun finishingAgainWhileVerifyingIsNotLogged() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        // Without a host that runs the journey, it stays in Verifying.
        world.repository.start().getOrThrow()
        world.finish()
        val finished = checkNotNull(world.journey)
        assertTrue(finished.phase is OngoingJourneyPhase.Verifying)

        world.goTo(30)
        world.finish()

        assertEquals(finished, world.journey)
        assertEquals(listOf(DiagnosticEvent.JourneyFinished(finished.id, isAutomatic = false)), world.finishedEvents())
    }

    @Test
    fun finishingAfterTheJourneyEndedByItselfIsNotLogged() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        world.start()
        world.goTo(tram.arrivesAt(4) + 16 * 60)
        val ended = checkNotNull(world.journey)
        assertTrue(ended.phase is OngoingJourneyPhase.Ended)

        // The Finish button of a notification that is still shown.
        world.finish()

        assertEquals(ended, world.journey)
        assertEquals(listOf(DiagnosticEvent.JourneyFinished(ended.id, isAutomatic = true)), world.finishedEvents())
    }

    @Test
    fun startingAgainWhileTrackingIsNotLogged() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        world.repository.start().getOrThrow()
        val active = checkNotNull(world.journey)

        world.repository.start().getOrThrow()

        assertEquals(active, world.journey)
        assertEquals(
            listOf(DiagnosticEvent.JourneyStarted(active.id)),
            world.diagnostics.events.filterIsInstance<DiagnosticEvent.JourneyStarted>(),
        )
    }

    @Test
    fun losingTheConnectionIsLoggedAsAProblem() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        world.start()
        world.goTo(30)
        world.isOnline = false
        world.goTo(120)
        world.isOnline = true
        world.goTo(180)

        val connection = world.diagnostics.events.filterIsInstance<DiagnosticEvent.JourneyConnection>()
        assertEquals(listOf(true, false), connection.map { it.isOffline }.takeLast(2))
        assertEquals(listOf(true, false), connection.map { it.isProblem }.takeLast(2))
    }

    @Test
    fun gettingTheConnectionBackAfterTheJourneyIsLogged() = runTest {
        val world = OngoingJourneyWorld(this, { tram.sightings(it..it) }, onTram)
        world.start()
        world.goTo(tram.leaves(2) + 10)
        world.isOnline = false
        world.goTo(tram.arrivesAt(4) + 30)
        world.finish()
        world.goTo(tram.arrivesAt(4) + 120)
        world.isOnline = true
        world.runAgain()
        world.goTo(tram.arrivesAt(4) + 180)

        val afterFinish = world.diagnostics.events.dropWhile { it !is DiagnosticEvent.JourneyFinished }
        assertEquals(
            listOf(false),
            afterFinish.filterIsInstance<DiagnosticEvent.JourneyConnection>().map { it.isOffline },
        )
        assertTrue(afterFinish.last() is DiagnosticEvent.JourneyEnded)
    }

    @Test
    fun lookingForTheFirstLocationIsNotAProblem() {
        val locating = DiagnosticEvent.LocationQuality("id", PlayerLocationStatus.LOCATING.name, accuracy = null)
        assertFalse(locating.isProblem)
        assertTrue(locating.copy(status = PlayerLocationStatus.TURNED_OFF.name).isProblem)
    }

    private fun OngoingJourneyWorld.lastMatched() =
        diagnostics.events.filterIsInstance<DiagnosticEvent.RidesMatched>().last()

    private fun OngoingJourneyWorld.finishedEvents() =
        diagnostics.events.filterIsInstance<DiagnosticEvent.JourneyFinished>()
}
