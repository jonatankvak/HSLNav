package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.rides.Spot
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.model.RideStatus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val MINUTE = 60

/** The end of fast travel is only known this exactly, and matching runs every five seconds. */
private const val TOLERANCE = 40

/** Often enough to follow a vehicle, and it keeps an hour of matching quick. */
private const val REPORT_SECONDS = 10

/** When an **Ongoing Journey** ends without a tap on Finish. */
class OngoingJourneyEndTest {
    private val stops = stopsEvery(spacing = 400, count = 12)
    private val tram = TestVehicle(stops)
    private val onTram = tram.passenger(boarding = 1, exit = 4)
    private val exit = tram.arrivesAt(4)

    @Test
    fun endsAQuarterAfterTheLastRide() = runTest {
        val world = startedWorld(onTram)

        world.assertEndsAt(exit + 15 * MINUTE)
    }

    @Test
    fun aRideThatGoesOnNeverEndsTheJourney() = runTest {
        val waiting = TestVehicle(stops.take(4), lastDwellSeconds = 90 * MINUTE)
        val world = startedWorld(waiting.passenger(boarding = 1, exit = 3), waiting)

        world.goTo(waiting.arrivesAt(3) + 62 * MINUTE)

        assertEquals(OngoingJourneyPhase.TRACKING, world.journey?.phase)
        assertEquals(RideStatus.ONGOING, world.journey?.rides?.single()?.status)
    }

    @Test
    fun timeWithoutALocationDoesNotCount() = runTest {
        val comesUp = exit + 20 * MINUTE
        val world = startedWorld({ if (it in exit + 2 * MINUTE until comesUp) null else onTram(it) })

        world.assertEndsAt(comesUp + 15 * MINUTE)
    }

    @Test
    fun noRideStaysWithoutALocationForAnHour() = runTest {
        val world = startedWorld({ if (it < exit + 2 * MINUTE) onTram(it) else null })

        world.assertEndsAt(exit + 60 * MINUTE)
    }

    @Test
    fun timeOfflineDoesNotCount() = runTest {
        val world = startedWorld(onTram)
        world.goTo(exit + 2 * MINUTE)
        world.isOnline = false
        val backOnline = exit + 10 * MINUTE
        world.goTo(backOnline)
        world.isOnline = true

        world.assertEndsAt(backOnline + 15 * MINUTE)
    }

    @Test
    fun beingOnAVehicleThatIsNotKnownYetDelaysTheEnd() = runTest {
        val unknown = unknownVehicle(startSecond = exit + 2 * MINUTE)
        val onUnknown = unknown.passenger(boarding = 0, exit = 3)
        val world = startedWorld({ if (it < exit + MINUTE) onTram(it) else onUnknown(it) }, tram, unknown)

        world.goTo(unknown.arrivesAt(3) + MINUTE)
        assertEquals(listOf(RideStatus.VERIFIED), world.journey?.rides?.map { it.status })

        world.assertEndsAt(unknown.arrivesAt(3) + 60 * MINUTE)
    }

    @Test
    fun waitsAnHourForTheFirstRide() = runTest {
        val world = startedWorld({ Spot(0.0, north = 900.0) })

        world.assertEndsAt(60 * MINUTE)
    }

    @Test
    fun waitsLongerForTheFirstRideWhileOnAVehicleThatIsNotKnownYet() = runTest {
        val unknown = unknownVehicle(startSecond = MINUTE)
        val world = startedWorld(unknown.passenger(boarding = 0, exit = 3), unknown)

        world.goTo(unknown.arrivesAt(3) + 62 * MINUTE)

        assertEquals(OngoingJourneyPhase.TRACKING, world.journey?.phase)
        assertEquals(emptyList<Any>(), world.journey?.rides)
    }

    /** Its trip was never found, and it halts for a long time at its last stop with the player on board. */
    private fun unknownVehicle(startSecond: Int) = TestVehicle(
        stops = stops.drop(4).take(4),
        startSecond = startSecond,
        lastDwellSeconds = 90 * MINUTE,
        route = "7",
        number = 2,
        knowsTrip = false,
    )

    private suspend fun TestScope.startedWorld(player: (Int) -> Spot?, vararg vehicles: TestVehicle = arrayOf(tram)) =
        OngoingJourneyWorld(
            test = this,
            sightings = { second ->
                if (second % REPORT_SECONDS == 0) vehicles.flatMap { it.sightings(second..second) } else emptyList()
            },
            player = player,
        ).also { it.start() }

    private fun OngoingJourneyWorld.assertEndsAt(second: Int) {
        goTo(second - 10)
        assertEquals("too early", OngoingJourneyPhase.TRACKING, journey?.phase)
        goTo(second + TOLERANCE)
        val finished = diagnostics.events.filterIsInstance<DiagnosticEvent.JourneyFinished>()
        assertEquals(listOf(true), finished.map { it.isAutomatic })
    }
}
