package com.proj.hslnav.core.location.internal

import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal class FusedLocationClient(
    private val client: FusedLocationProviderClient,
    private val playServicesStatus: () -> Int,
) : LocationClient {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        client = LocationServices.getFusedLocationProviderClient(context),
        playServicesStatus = { GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) },
    )

    override fun locationUpdates(): Flow<LocationClientEvent> = callbackFlow {
        // When Play Services is missing, disabled or outdated, the request below never completes.
        val status = playServicesStatus()
        if (status != ConnectionResult.SUCCESS) {
            throw LocationClientException("Google Play Services is unavailable (status $status).")
        }
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { trySend(it.toReading()) }
            }
        }
        try {
            client.requestLocationUpdates(updateRequest, callback, Looper.getMainLooper())
                .addOnSuccessListener { trySend(LocationClientEvent.Started) }
                .addOnFailureListener { failure ->
                    close(
                        failure as? SecurityException
                            ?: LocationClientException("Location updates could not start.", failure),
                    )
                }
        } catch (revoked: SecurityException) {
            close(revoked)
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    private fun Location.toReading() = LocationClientEvent.Reading(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        timestampMillis = time,
    )

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 5_000L
        const val MIN_UPDATE_INTERVAL_MILLIS = 2_000L

        // Play Services lowers the precision itself when only approximate access is granted.
        val updateRequest: LocationRequest =
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MILLIS)
                .setMinUpdateIntervalMillis(MIN_UPDATE_INTERVAL_MILLIS)
                .build()
    }
}
