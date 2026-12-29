package com.proj.hslnav.core.network

sealed class NetworkFailure(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Configuration : NetworkFailure("The Digitransit API key is missing.")

    /** @property mqttReasonCode why the vehicle feed failed, when the MQTT library says so. */
    class Transport(cause: Throwable, val mqttReasonCode: Int? = null) :
        NetworkFailure("The Digitransit request failed.", cause)

    class Http(
        val statusCode: Int,
        val retryAfterSeconds: Long?,
        cause: Throwable,
    ) : NetworkFailure("Digitransit returned HTTP $statusCode.", cause)

    class GraphQl(val messages: List<String>) : NetworkFailure(
        messages.joinToString(prefix = "Digitransit returned GraphQL errors: "),
    )

    class InvalidPayload(val field: String) : NetworkFailure(
        "Digitransit returned an invalid value for $field.",
    )
}
