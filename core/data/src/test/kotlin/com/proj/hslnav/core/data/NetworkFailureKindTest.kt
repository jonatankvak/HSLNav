package com.proj.hslnav.core.data

import com.proj.hslnav.core.network.NetworkFailure
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkFailureKindTest {
    @Test
    fun namesTheRealCauseEvenWhenALibraryWrappedIt() {
        mapOf(
            SocketTimeoutException() to "transport_timeout",
            UnknownHostException("host") to "transport_no_dns",
            ConnectException() to "transport_no_connection",
            SocketException() to "transport_connection_lost",
            EOFException() to "transport_connection_lost",
            SSLHandshakeException("bad") to "transport_tls",
            IOException("unknown") to "transport_other",
        ).forEach { (cause, kind) ->
            assertEquals(kind, NetworkFailure.Transport(cause).diagnosticKind())
            assertEquals(kind, NetworkFailure.Transport(IllegalStateException(IOException(cause))).diagnosticKind())
        }
    }

    @Test
    fun namesTheReasonOfTheVehicleFeedOnlyWithoutAKnownCause() {
        val unknown = NetworkFailure.Transport(IOException(), mqttReasonCode = 32000)
        val known = NetworkFailure.Transport(IOException(EOFException()), mqttReasonCode = 32109)

        assertEquals("transport_mqtt_32000", unknown.diagnosticKind())
        assertEquals("transport_connection_lost", known.diagnosticKind())
    }

    @Test
    fun aChainThatLeadsBackToItselfEnds() {
        val first = IOException("first")
        first.initCause(IOException("second", first))

        assertEquals("transport_other", NetworkFailure.Transport(first).diagnosticKind())
    }
}
