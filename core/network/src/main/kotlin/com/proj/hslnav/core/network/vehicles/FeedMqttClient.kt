package com.proj.hslnav.core.network.vehicles

import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.internal.NetworkModule
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/**
 * Works around a thread leak in Paho 1.2.5. It starts its threads one by one, and waits forever for
 * the next one if the connection closes in between.
 */
internal class FeedMqttClient(brokerUri: String, clientId: String) :
    MqttAsyncClient(brokerUri, clientId, MemoryPersistence()) {
    override fun createNetworkModules(address: String, options: MqttConnectOptions): Array<NetworkModule> =
        super.createNetworkModules(address, options)
            .map<NetworkModule, NetworkModule>(::WriteFirstNetworkModule)
            .toTypedArray()
}

/**
 * Hides everything the broker does, including closing the connection, until the client writes. Its
 * first write is the connect message, and by then all its threads are running.
 */
private class WriteFirstNetworkModule(private val module: NetworkModule) : NetworkModule by module {
    private val hasWritten = CountDownLatch(1)

    override fun getInputStream(): InputStream = object : FilterInputStream(module.inputStream) {
        override fun available(): Int = if (hasWritten.count > 0) 0 else super.available()

        override fun read(): Int {
            awaitFirstWrite()
            return super.read()
        }

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            awaitFirstWrite()
            return super.read(bytes, offset, length)
        }
    }

    override fun getOutputStream(): OutputStream = object : FilterOutputStream(module.outputStream) {
        override fun write(byte: Int) {
            hasWritten.countDown()
            out.write(byte)
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            hasWritten.countDown()
            out.write(bytes, offset, length)
        }
    }

    /** Times out like the socket itself does, which makes the client try to read again. */
    private fun awaitFirstWrite() {
        if (!hasWritten.await(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)) throw SocketTimeoutException()
    }
}

private const val READ_TIMEOUT_SECONDS = 1L
