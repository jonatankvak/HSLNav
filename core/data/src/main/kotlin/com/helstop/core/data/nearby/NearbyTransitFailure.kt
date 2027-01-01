package com.helstop.core.data.nearby

sealed class NearbyTransitFailure(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class InvalidQuery(message: String) : NearbyTransitFailure(message)

    class Configuration(cause: Throwable) : NearbyTransitFailure("Nearby transit is not configured.", cause)

    /** The phone could not reach Digitransit. */
    class Connection(cause: Throwable) : NearbyTransitFailure("Nearby transit could not be loaded.", cause)

    class ServiceUnavailable(
        val statusCode: Int,
        cause: Throwable,
    ) : NearbyTransitFailure("Digitransit is not working.", cause)

    class Authorization(
        val statusCode: Int,
        cause: Throwable,
    ) : NearbyTransitFailure("Digitransit rejected the configured credential.", cause)

    class RateLimited(
        val retryAfterSeconds: Long?,
        cause: Throwable,
    ) : NearbyTransitFailure("Digitransit rate limit reached.", cause)

    class RequestRejected(
        val statusCode: Int,
        cause: Throwable,
    ) : NearbyTransitFailure("Digitransit rejected the request.", cause)

    class InvalidResponse(cause: Throwable) : NearbyTransitFailure("Nearby transit returned invalid data.", cause)
}
