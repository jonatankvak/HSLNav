package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.offline
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMonitorTest {
    private val tram = TestVehicle(stopsEvery(spacing = 400, count = 12))
    private val log = OngoingJourneyLog("live", 0.toMillis())
    private val monitor = FeedMonitor(log, 0.toMillis())

    @Test
    fun connectingAtTheStartIsNotOffline() {
        monitor.onConnection(isConnected = false, 1.toMillis())
        monitor.onConnection(isConnected = true, 4.toMillis())

        assertFalse(update(second = 5))
        assertFalse(update(second = 60))
        assertFalse(log.isOffline)
    }

    @Test
    fun aLostConnectionCountsFromTheLastVehicleSeen() {
        connectAt(1)
        see(second = 100)
        monitor.onConnection(isConnected = false, 140.toMillis())

        assertTrue(update(second = 150))
        assertEquals(listOf(offline(from = 100, to = null)), log.offlinePeriods)
        assertFalse("only once", update(second = 155))
    }

    @Test
    fun aQuietStreetDoesNotMakeTheOfflineTimeLonger() {
        connectAt(1)
        see(second = 100)
        monitor.onConnection(isConnected = false, 1_000.toMillis())
        update(second = 1_010)

        assertEquals(listOf(offline(from = 940, to = null)), log.offlinePeriods)
    }

    @Test
    fun beingOnlineAgainWaitsForTheFollowedVehicle() {
        loseConnectionAt(100)
        monitor.onConnection(isConnected = true, 300.toMillis())

        assertFalse(update(second = 305))
        assertTrue(log.isOffline)
        see(second = 306)
        assertTrue(update(second = 310))
        assertEquals(offline(from = 100, to = 300), log.offlinePeriods.single())
    }

    @Test
    fun aFollowedVehicleThatIsGoneIsNotWaitedForLong() {
        loseConnectionAt(100)
        monitor.onConnection(isConnected = true, 300.toMillis())

        assertFalse(update(second = 319))
        assertTrue(update(second = 320))
        assertFalse(log.isOffline)
    }

    @Test
    fun losingTheConnectionAgainWhileLookingKeepsOnePeriod() {
        loseConnectionAt(100)
        monitor.onConnection(isConnected = true, 300.toMillis())
        monitor.onConnection(isConnected = false, 310.toMillis())
        assertFalse(update(second = 330))
        monitor.onConnection(isConnected = true, 400.toMillis())
        update(second = 420)

        assertEquals(offline(from = 100, to = 400), log.offlinePeriods.single())
    }

    @Test
    fun theTimeTheAppWasClosedCountsAsOffline() {
        see(second = 100)
        val afterRestart = FeedMonitor(log, 500.toMillis())
        afterRestart.onConnection(isConnected = true, 502.toMillis())

        assertTrue(afterRestart.update(emptySet(), 505.toMillis()))
        assertTrue(afterRestart.update(emptySet(), 510.toMillis()))
        assertEquals(offline(from = 100, to = 502), log.offlinePeriods.single())
    }

    private fun connectAt(second: Int) {
        monitor.onConnection(isConnected = true, second.toMillis())
        update(second)
    }

    private fun loseConnectionAt(second: Int) {
        connectAt(1)
        see(second)
        monitor.onConnection(isConnected = false, second.toMillis())
        update(second + 10)
    }

    private fun see(second: Int) {
        log.addSightings(tram.sightings(second..second), second.toMillis())
    }

    private fun update(second: Int) = monitor.update(setOf(tram.id), second.toMillis())
}
