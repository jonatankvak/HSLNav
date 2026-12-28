package com.proj.hslnav.core.data

import com.proj.hslnav.core.network.NetworkFailure

/**
 * Only the kind of failure, such as `http_500` or `transport_SocketTimeoutException`. Message texts
 * are left out, because they could repeat what was asked for.
 */
internal fun NetworkFailure.diagnosticKind(): String = when (this) {
    is NetworkFailure.Configuration -> "configuration"
    is NetworkFailure.Http -> "http_$statusCode"
    is NetworkFailure.GraphQl -> "graphql"
    is NetworkFailure.InvalidPayload -> "invalid_payload"
    is NetworkFailure.Transport -> "transport_${cause?.javaClass?.simpleName ?: "io"}"
}
