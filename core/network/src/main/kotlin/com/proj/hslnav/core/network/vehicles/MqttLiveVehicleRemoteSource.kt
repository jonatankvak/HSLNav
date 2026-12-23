package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.network.NetworkFailure
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/**
 * HSL's high-frequency positioning feed. It needs no login or API key, unlike the routing API.
 * See https://digitransit.fi/en/developers/apis/5-realtime-api/vehicle-positions/high-frequency-positioning/
 */
class MqttLiveVehicleRemoteSource internal constructor(
    private val brokerUri: String,
    private val replyTimeoutMillis: Long = REPLY_TIMEOUT_MILLIS,
) : LiveVehicleRemoteSource {
    @Inject
    constructor() : this("ssl://mqtt.hsl.fi:8883")

    override fun observeVehicles(filters: Flow<NetworkVehicleFilter>): Flow<NetworkVehicleFeedEvent> =
        callbackFlow {
            val client = MqttAsyncClient(brokerUri, "hslnav-${UUID.randomUUID()}", MemoryPersistence())
            try {
                client.setCallback(FeedCallback(this))
                client.awaitAction { connect(connectOptions(), null, it) }
                var topics: Set<String>? = null
                filters.map(NetworkVehicleFilter::toHfpTopics).distinctUntilChanged().collect { wanted ->
                    client.replaceTopics(current = topics.orEmpty(), wanted = wanted)
                    if (topics == null) send(NetworkVehicleFeedEvent.Connected)
                    topics = wanted
                }
                awaitClose()
            } catch (error: MqttException) {
                throw NetworkFailure.Transport(error)
            } finally {
                client.shutDown()
            }
        }
            // A slow collector loses the newest positions instead of blocking the connection.
            .buffer(POSITION_BUFFER_SIZE)
            .flowOn(Dispatchers.IO)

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

    private suspend fun MqttAsyncClient.awaitAction(
        start: MqttAsyncClient.(IMqttActionListener) -> Unit,
    ): IMqttToken = withTimeoutOrNull(replyTimeoutMillis) {
        suspendCancellableCoroutine { continuation ->
            start(
                object : IMqttActionListener {
                    override fun onSuccess(asyncActionToken: IMqttToken) = continuation.resume(asyncActionToken)

                    override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable) =
                        continuation.resumeWithException(exception)
                },
            )
        }
    } ?: throw NetworkFailure.Transport(IOException("The vehicle feed did not reply."))

    private companion object {
        const val POSITION_BUFFER_SIZE = 512
    }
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
) : MqttCallback {
    override fun messageArrived(topic: String, message: MqttMessage) {
        val position = parseHfpPosition(topic, message.payload.decodeToString()) ?: return
        events.trySend(NetworkVehicleFeedEvent.PositionReceived(position))
    }

    override fun connectionLost(cause: Throwable?) {
        events.close(NetworkFailure.Transport(cause ?: IOException("The vehicle feed closed the connection.")))
    }

    override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
}

private fun connectOptions() = MqttConnectOptions().apply {
    isCleanSession = true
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
