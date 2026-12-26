package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.FakeLocationOverride
import com.proj.hslnav.core.location.LocationState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Switches between the real client and the fake location, without the two ever mixing. */
internal class OverridableLocationClient(
    private val realClient: LocationClient,
    private val fakeLocation: FakeLocationOverride,
) : LocationClient {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun locationUpdates(): Flow<LocationClientEvent> =
        fakeLocation.fix
            .map { it != null }
            .distinctUntilChanged()
            .flatMapLatest { isFaked ->
                if (isFaked) {
                    fakeLocation.fix.filterNotNull().map(LocationState.Fix::toReading)
                } else {
                    realClient.locationUpdates()
                }
            }
}

private fun LocationState.Fix.toReading() = LocationClientEvent.Reading(
    latitude = position.latitude,
    longitude = position.longitude,
    accuracyMeters = accuracyMeters,
    timestampMillis = timestampMillis,
    isMock = true,
)
