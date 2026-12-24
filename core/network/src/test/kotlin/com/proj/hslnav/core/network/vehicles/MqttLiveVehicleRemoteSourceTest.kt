package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.network.NetworkFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs against a real socket, so it covers the MQTT client as well as our use of it. */
class MqttLiveVehicleRemoteSourceTest {
    private var broker = FakeMqttBroker()
    private val filters = MutableStateFlow<NetworkVehicleFilter>(vehicle(1))

    @After
    fun everyConnectionIsReleased() = runFeedTest {
        // Checked before the broker closes, because that would end forgotten connections too.
        val isReleased = withTimeoutOrNull(5_000) { while (feedThreads().isNotEmpty()) delay(50) } != null
        val leftOver = feedThreads()
        broker.close()
        assertTrue("Still running: $leftOver", isReleased)
    }

    @Test
    fun deliversPositionsAfterSubscribing() = runFeedTest {
        val events = Channel<NetworkVehicleFeedEvent>(Channel.UNLIMITED)
        val collection = launch { source().observeVehicles(filters).collect(events::send) }

        assertEquals(NetworkVehicleFeedEvent.Connected, events.receive())
        broker.publish("/hfp/v2/journey/ongoing/vp/broken", "{")
        broker.publish(TOPIC, PAYLOAD)
        val received = events.receive() as NetworkVehicleFeedEvent.PositionReceived

        assertEquals(NetworkVehicleId(40, 1), received.position.vehicleId)
        collection.cancelAndJoin()
    }

    @Test
    fun newFilterReplacesTopicsOnTheSameConnection() = runFeedTest {
        val collection = launch { source().observeVehicles(filters).collect() }
        assertEquals("connect", broker.nextCall())
        assertEquals("subscribe [${topic(1)}]", broker.nextCall())

        filters.value = vehicle(2)

        assertEquals("subscribe [${topic(2)}]", broker.nextCall())
        assertEquals("unsubscribe [${topic(1)}]", broker.nextCall())
        collection.cancelAndJoin()
    }

    @Test
    fun cancellingTheCollectorClosesTheConnection() = runFeedTest {
        val collection = launch { source().observeVehicles(filters).collect() }
        assertEquals("connect", broker.nextCall())
        broker.nextCall()

        collection.cancelAndJoin()

        assertEquals("closed", broker.nextCall())
    }

    @Test
    fun lostConnectionFailsTheFlowAndANewCollectorConnectsAgain() = runFeedTest {
        val connected = CompletableDeferred<Unit>()
        val failure = async {
            failureOf { source().observeVehicles(filters).collect { connected.complete(Unit) } }
        }
        connected.await()

        broker.dropConnection()

        assertTrue(failure.await() is NetworkFailure.Transport)
        assertEquals(NetworkVehicleFeedEvent.Connected, source().observeVehicles(filters).first())
    }

    @Test
    fun unreachableBrokerFailsTheFlow() = runFeedTest {
        broker.close()

        assertTrue(failureOf { source().observeVehicles(filters).collect() } is NetworkFailure.Transport)
    }

    @Test
    fun refusedSubscriptionFailsTheFlow() = runFeedTest {
        broker.close()
        broker = FakeMqttBroker(refuseSubscriptions = true)

        assertTrue(failureOf { source().observeVehicles(filters).collect() } is NetworkFailure.Transport)
    }

    @Test
    fun brokerThatNeverRepliesFailsTheFlowAndIsDisconnected() = runFeedTest {
        broker.close()
        broker = FakeMqttBroker(ignoreConnect = true)
        val source = MqttLiveVehicleRemoteSource(broker.uri, replyTimeoutMillis = 1_500)

        assertTrue(failureOf { source.observeVehicles(filters).collect() } is NetworkFailure.Transport)
        assertEquals("connect", broker.nextCall())
        assertEquals("closed", broker.nextCall())
        assertNull("must not connect again", broker.nextCallOrNull(timeoutMillis = 1_000))
    }

    @Test
    fun cancellingWhileConnectingReleasesTheConnection() = runFeedTest {
        // The client starts its threads one by one, so stop it at several points.
        for (delayMillis in listOf(1L, 20, 50, 100, 200, 300)) {
            val collection = launch { source().observeVehicles(filters).collect() }
            delay(delayMillis)
            collection.cancelAndJoin()
        }
    }

    @Test
    fun brokerThatClosesTheConnectionAtOnceFailsTheFlow() = runFeedTest {
        for (closeAfterMillis in listOf(0L, 50, 120, 180, 230, 280)) {
            broker.close()
            broker = FakeMqttBroker(closeAfterMillis = closeAfterMillis)

            assertTrue(failureOf { source().observeVehicles(filters).collect() } is NetworkFailure.Transport)
        }
    }

    private fun feedThreads(): List<String> =
        Thread.getAllStackTraces().keys.map { it.name }.filter { "hslnav-" in it }

    private fun source() = MqttLiveVehicleRemoteSource(broker.uri)

    private fun runFeedTest(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, block) }

    private suspend fun failureOf(block: suspend () -> Unit): Throwable? = runCatching { block() }.exceptionOrNull()

    private companion object {
        const val TOPIC =
            "/hfp/v2/journey/ongoing/vp/tram/0040/00001/1003/2/Olympiaterm./21:20/1171444/0/60;24/19/92/16"
        const val PAYLOAD = """{"VP":{"desi":"3","dir":"2","oper":40,"veh":1,"tst":"2026-12-23T19:27:08.256Z",""" +
            """"lat":60.191756,"long":24.926232,"oday":"2026-12-23","start":"21:20","loc":"GPS","stop":null,""" +
            """"route":"1003"}}"""

        fun vehicle(number: Int) = NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = 40, number))

        fun topic(number: Int) = "/hfp/v2/journey/ongoing/vp/+/0040/0000$number/#"
    }
}
