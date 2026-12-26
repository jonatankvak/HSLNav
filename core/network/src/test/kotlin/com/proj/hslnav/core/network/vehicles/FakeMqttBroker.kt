package com.proj.hslnav.core.network.vehicles

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CONNECT = 1
private const val PUBLISH = 3
private const val SUBSCRIBE = 8
private const val UNSUBSCRIBE = 10

/** Just enough of an MQTT 3.1.1 broker to accept one client at a time over a real socket. */
internal class FakeMqttBroker(
    private val refuseSubscriptions: Boolean = false,
    private val ignoreConnect: Boolean = false,
    private val closeAfterMillis: Long? = null,
    private val publishOnSubscribe: Pair<String, String>? = null,
) : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val calls = LinkedBlockingQueue<String>()

    @Volatile private var client: Socket? = null

    val uri = "tcp://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                try {
                    server.accept().also { client = it }.use(::serve)
                } catch (_: IOException) {
                    // The client went away, or the test closed the broker.
                }
                calls += "closed"
            }
        }
    }

    /** Waits for the next thing the client did: connect, subscribe, unsubscribe or close. */
    suspend fun nextCall(): String = checkNotNull(nextCallOrNull(timeoutMillis = 5_000)) { "The client did nothing." }

    suspend fun nextCallOrNull(timeoutMillis: Long): String? = withContext(Dispatchers.IO) {
        calls.poll(timeoutMillis, TimeUnit.MILLISECONDS)
    }

    fun publish(topic: String, payload: String) {
        checkNotNull(client).getOutputStream().apply {
            write(publishPacket(topic, payload))
            flush()
        }
    }

    fun dropConnection() = checkNotNull(client).close()

    override fun close() {
        server.close()
        client?.close()
    }

    private fun serve(socket: Socket) {
        val input = DataInputStream(socket.getInputStream())
        val output = DataOutputStream(socket.getOutputStream())
        if (closeAfterMillis != null) {
            Thread.sleep(closeAfterMillis)
            return
        }
        while (true) {
            val type = input.readUnsignedByte() shr 4
            val body = ByteArray(input.readRemainingLength()).also(input::readFully)
            when (type) {
                CONNECT -> {
                    if (!ignoreConnect) output.write(byteArrayOf(0x20, 2, 0, 0))
                    calls += "connect"
                }
                SUBSCRIBE -> {
                    val topics = body.topics(hasQos = true)
                    val result = if (refuseSubscriptions) 0x80 else 0
                    publishOnSubscribe?.let { (topic, payload) ->
                        output.write(publishPacket(topic, payload))
                    }
                    output.write(byteArrayOf(0x90.toByte(), (2 + topics.size).toByte(), body[0], body[1]))
                    output.write(ByteArray(topics.size) { result.toByte() })
                    output.flush()
                    calls += "subscribe $topics"
                }
                UNSUBSCRIBE -> {
                    output.write(byteArrayOf(0xB0.toByte(), 2, body[0], body[1]))
                    calls += "unsubscribe ${body.topics(hasQos = false)}"
                }
            }
        }
    }

    private fun ByteArray.topics(hasQos: Boolean): List<String> = buildList {
        val body = DataInputStream(inputStream(2, this@topics.size - 2))
        while (body.available() > 0) {
            add(body.readUTF())
            if (hasQos) body.readByte()
        }
    }

    private fun DataInputStream.readRemainingLength(): Int {
        var length = 0
        var shift = 0
        do {
            val byte = readUnsignedByte()
            length = length or ((byte and 0x7F) shl shift)
            shift += 7
        } while (byte and 0x80 != 0)
        return length
    }

    private fun remainingLength(size: Int): ByteArray =
        if (size < 0x80) {
            byteArrayOf(size.toByte())
        } else {
            byteArrayOf((size and 0x7F or 0x80).toByte(), (size shr 7).toByte())
        }

    private fun publishPacket(topic: String, payload: String): ByteArray {
        val body = topic.withLength() + payload.toByteArray()
        return byteArrayOf((PUBLISH shl 4).toByte()) + remainingLength(body.size) + body
    }

    private fun String.withLength(): ByteArray =
        toByteArray().let { byteArrayOf((it.size shr 8).toByte(), it.size.toByte()) + it }
}
