package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.network.NetworkFailure
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage

/**
 * HSL's high-frequency positioning feed. It needs no login or API key, unlike the routing API.
 * See https://digitransit.fi/en/developers/apis/5-realtime-api/vehicle-positions/high-frequency-positioning/
 */
@Singleton
class MqttLiveVehicleRemoteSource internal constructor(
    private val brokerUri: String,
    /** Outlives the collectors, because a client that is still connecting cannot be stopped yet. */
    private val cleanupScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val replyTimeoutMillis: Long = REPLY_TIMEOUT_MILLIS,
    private val clientFactory: (brokerUri: String, clientId: String) -> MqttAsyncClient = ::FeedMqttClient,
) : LiveVehicleRemoteSource {
    @Inject
    constructor(
        @ApplicationScope cleanupScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this("ssl://mqtt.hsl.fi:8883", cleanupScope, ioDispatcher)

    override fun observeVehicles(filters: Flow<NetworkVehicleFilter>): Flow<NetworkVehicleFeedEvent> =
        callbackFlow {
            var client: MqttAsyncClient? = null
            val connectEnded = CompletableDeferred<Unit>()
            try {
                val mqttClient = clientFactory(brokerUri, "hslnav-${UUID.randomUUID()}")
                client = mqttClient
                val callback = FeedCallback(this, POSITION_BUFFER_SIZE)
                mqttClient.setCallback(callback)
                mqttClient.awaitAction(onEnd = { connectEnded.complete(Unit) }) {
                    connect(connectOptions(), null, it)
                }
                var topics: Set<String>? = null
                filters.map(NetworkVehicleFilter::toHfpTopics).distinctUntilChanged().collect { wanted ->
                    mqttClient.replaceTopics(current = topics.orEmpty(), wanted = wanted)
                    if (topics == null) callback.markConnected()
                    topics = wanted
                }
                awaitClose()
            } catch (error: MqttException) {
                throw NetworkFailure.Transport(error)
            } finally {
                val mqttClient = client
                if (mqttClient != null) {
                    if (connectEnded.isCompleted) {
                        mqttClient.shutDown()
                    } else {
                        mqttClient.shutDownAfter(connectEnded)
                    }
                }
            }
        }
            // A slow collector loses the newest positions instead of blocking the connection.
            .buffer(POSITION_BUFFER_SIZE)
            .flowOn(ioDispatcher)

    private suspend fun MqttAsyncClient.replaceTopics(current: Set<String>, wanted: Set<String>) {
        val added = (wanted - current).toTypedArray()
        val removed = (current - wanted).toTypedArray()
        if (added.isNotEmpty()) {
            val token = awaitAction { subscribe(added, IntArray(added.size), null, it) }
            if (SUBSCRIPTION_REFUSED in token.grantedQos) {
                throw MqttException(MqttException.REASON_CODE_SUBSCRIBE_FAILED.toInt())
            }
        }
        if (removed.isNotEmpty()) awaitAction { unsubscribe(removed, null, it) }
    }

    /** Stopping the client while it connects would leave its threads or its connection behind. */
    private fun MqttAsyncClient.shutDownAfter(connectEnded: Deferred<Unit>) {
        cleanupScope.launch(ioDispatcher) {
            withTimeoutOrNull(replyTimeoutMillis) { connectEnded.await() }
            shutDown()
        }
    }

    private suspend fun MqttAsyncClient.awaitAction(
        onEnd: () -> Unit = {},
        start: MqttAsyncClient.(IMqttActionListener) -> Unit,
    ): IMqttToken = withTimeoutOrNull(replyTimeoutMillis) {
        suspendCancellableCoroutine { continuation ->
            val listener = object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken) {
                    onEnd()
                    if (continuation.isActive) continuation.resume(asyncActionToken)
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable) {
                    onEnd()
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception.toFeedFailure())
                    }
                }
            }
            var started = false
            try {
                start(listener)
                started = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                if (continuation.isActive) {
                    continuation.resumeWithException(failure.toFeedFailure())
                }
            } finally {
                if (!started) onEnd()
            }
        }
    } ?: throw NetworkFailure.Transport(IOException("The vehicle feed did not reply."))

    private companion object {
        const val POSITION_BUFFER_SIZE = 512
    }
}

private fun Throwable.toFeedFailure(): Throwable = when (this) {
    is CancellationException, is Error, is NetworkFailure -> this
    else -> NetworkFailure.Transport(this)
}

private const val CONNECT_TIMEOUT_SECONDS = 15
private const val KEEP_ALIVE_SECONDS = 30

/**
 * The client itself waits forever for a reply, for example when the signal drops while connecting.
 * This leaves time for the socket and the TLS handshake, which each have [CONNECT_TIMEOUT_SECONDS].
 */
private const val REPLY_TIMEOUT_MILLIS = 30_000L

/** The client always waits this long, because nothing confirms a disconnect. Only the send matters. */
private const val SHUTDOWN_TIMEOUT_MILLIS = 100L
private const val SUBSCRIPTION_REFUSED = 128

private class FeedCallback(
    private val events: ProducerScope<NetworkVehicleFeedEvent>,
    private val maxBufferedPositions: Int,
) : MqttCallback {
    private val lock = Any()
    private var connected = false
    private val pendingPositions = ArrayDeque<NetworkVehicleFeedEvent.PositionReceived>()

    fun markConnected() {
        synchronized(lock) {
            if (connected) return
            connected = true
            events.trySend(NetworkVehicleFeedEvent.Connected)
            while (pendingPositions.isNotEmpty()) {
                events.trySend(pendingPositions.removeFirst())
            }
        }
    }

    override fun messageArrived(topic: String, message: MqttMessage) {
        val position = parseHfpPosition(topic, message.payload.decodeToString()) ?: return
        val event = NetworkVehicleFeedEvent.PositionReceived(position)
        synchronized(lock) {
            if (connected) {
                events.trySend(event)
            } else {
                if (pendingPositions.size >= maxBufferedPositions) {
                    pendingPositions.removeFirst()
                }
                pendingPositions.addLast(event)
            }
        }
    }

    override fun connectionLost(cause: Throwable?) {
        events.close(NetworkFailure.Transport(cause ?: IOException("The vehicle feed closed the connection.")))
    }

    override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
}

private fun connectOptions() = MqttConnectOptions().apply {
    isCleanSession = true
    // By default the client tries an older version after a failure, even when it is being shut down.
    mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
    isAutomaticReconnect = false
    connectionTimeout = CONNECT_TIMEOUT_SECONDS
    keepAliveInterval = KEEP_ALIVE_SECONDS
}

private fun MqttAsyncClient.shutDown() {
    try {
        disconnectForcibly(0, SHUTDOWN_TIMEOUT_MILLIS)
    } catch (_: MqttException) {
        // The connection was never made, or is already gone.
    }
    try {
        close(true)
    } catch (_: MqttException) {
        // Nothing is left to release.
    }
}
