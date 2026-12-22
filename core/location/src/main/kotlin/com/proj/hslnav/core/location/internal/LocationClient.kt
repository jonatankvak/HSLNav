package com.proj.hslnav.core.location.internal

import kotlinx.coroutines.flow.Flow

internal sealed interface LocationClientEvent {
    /** The provider accepted the request. Readings may already have arrived. */
    data object Started : LocationClientEvent

    data class Reading(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float?,
        val timestampMillis: Long,
    ) : LocationClientEvent
}

/** The location provider is missing, or could not start delivering updates. */
internal class LocationClientException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal interface LocationClient {
    /**
     * Requests updates until collection stops. Fails with [SecurityException] when access was
     * revoked and with [LocationClientException] for every other provider failure.
     */
    fun locationUpdates(): Flow<LocationClientEvent>
}
