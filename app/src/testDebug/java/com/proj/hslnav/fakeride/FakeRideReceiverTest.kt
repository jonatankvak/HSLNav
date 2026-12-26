package com.proj.hslnav.fakeride

import com.proj.hslnav.core.location.FakeLocationOverride
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeRideReceiverTest {
    private val vehicles = FakeLiveVehicles()
    private val fakeLocation = FakeLocationOverride()
    private val logs = mutableListOf<String>()
    private val warnings = mutableListOf<String>()

    @Test
    fun startActionParsesExtrasAndStartsRide() = runTest {
        vehicles.followed.value = LiveVehicles(
            isConnected = true,
            vehicles = listOf(liveVehicle(number = 446, latitude = 60.19, at = 1)),
        )
        val extras = mapOf("vehicle" to "40/446", "mode" to "tram", "route" to "3")

        dispatchFakeRideAction(
            controller = controller(),
            action = "START",
            extra = extras::get,
            warn = warnings::add,
        )
        runCurrent()

        assertTrue(warnings.isEmpty())
        assertEquals(LiveVehicleId(40, 446), vehicles.followedId)
        assertEquals(60.19, fakeLocation.fix.value?.position?.latitude)
    }

    @Test
    fun startActionWithInvalidExtrasLogsWarningWithoutStarting() = runTest {
        dispatchFakeRideAction(
            controller = controller(),
            action = "START",
            extra = mapOf("vehicle" to "40/foo/446")::get,
            warn = warnings::add,
        )
        runCurrent()

        assertEquals(1, warnings.size)
        assertNull(vehicles.followedId)
        assertNull(fakeLocation.fix.value)
    }

    @Test
    fun getOffAndStopActionsForwardToController() = runTest {
        vehicles.followed.value = LiveVehicles(
            isConnected = true,
            vehicles = listOf(liveVehicle(number = 446, latitude = 60.19, at = 1)),
        )
        val controller = controller()
        dispatchFakeRideAction(
            controller = controller,
            action = "START",
            extra = mapOf("vehicle" to "40/446")::get,
            warn = warnings::add,
        )
        runCurrent()

        dispatchFakeRideAction(controller = controller, action = "GET_OFF", warn = warnings::add)
        runCurrent()
        assertEquals("Got off. Staying here.", logs.last())
        assertEquals(60.19, fakeLocation.fix.value?.position?.latitude)

        dispatchFakeRideAction(controller = controller, action = "STOP", warn = warnings::add)
        runCurrent()
        assertNull(fakeLocation.fix.value)
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun unknownOrNullActionLogsWarning() = runTest {
        val controller = controller()

        dispatchFakeRideAction(controller = controller, action = "FLY", warn = warnings::add)
        dispatchFakeRideAction(controller = controller, action = null, warn = warnings::add)
        runCurrent()

        assertEquals(2, warnings.size)
        assertTrue(warnings[0].contains("FLY"))
        assertTrue(warnings[1].contains("null"))
    }

    private fun TestScope.controller() = FakeRideController(
        liveVehicles = vehicles,
        fakeLocation = fakeLocation,
        scope = backgroundScope,
        clockMillis = { currentTime },
        log = logs::add,
    )
}
