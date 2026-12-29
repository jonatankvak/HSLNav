package com.proj.hslnav.core.data

import com.proj.hslnav.core.network.NetworkFailure
import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Libraries wrap the real cause a few times, and a chain can even lead back to itself. */
private const val MAX_CAUSES = 8

/**
 * Only the kind of failure, such as `http_500` or `transport_timeout`. Message texts are left out,
 * because they could repeat what was asked for. The names are fixed, because release builds rename
 * the classes of libraries.
 */
internal fun NetworkFailure.diagnosticKind(): String = when (this) {
    is NetworkFailure.Configuration -> "configuration"
    is NetworkFailure.Http -> "http_$statusCode"
    is NetworkFailure.GraphQl -> "graphql"
    is NetworkFailure.InvalidPayload -> "invalid_payload"
    is NetworkFailure.Transport ->
        generateSequence(cause) { it.cause }.take(MAX_CAUSES).firstNotNullOfOrNull { it.transportKind() }
            ?: mqttReasonCode?.let { "transport_mqtt_$it" }
            ?: "transport_other"
}

private fun Throwable.transportKind(): String? = when (this) {
    is SocketTimeoutException -> "transport_timeout"
    is UnknownHostException -> "transport_no_dns"
    is ConnectException, is NoRouteToHostException -> "transport_no_connection"
    is SocketException, is EOFException -> "transport_connection_lost"
    is SSLException -> "transport_tls"
    else -> null
}
