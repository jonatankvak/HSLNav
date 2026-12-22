package com.proj.hslnav.core.location.internal

import kotlinx.coroutines.flow.Flow

internal data class LocationReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timestampMillis: Long,
)

/** The location provider is missing, or could not start or continue delivering updates. */
internal class LocationClientException(cause: Throwable) : Exception(cause)

internal interface LocationClient {
    /**
     * Requests updates until collection stops. Fails with [SecurityException] when access was
     * revoked and with [LocationClientException] for every other provider failure.
     */
    fun locationReadings(): Flow<LocationReading>
}
