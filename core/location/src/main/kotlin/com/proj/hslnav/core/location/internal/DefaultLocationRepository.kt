package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.retryWhen

internal class DefaultLocationRepository @Inject constructor(
    private val accessChecker: LocationAccessChecker,
    private val client: LocationClient,
) : LocationRepository {
    /** Every request makes active collectors start over. The first one is replayed to new collectors. */
    private val refreshRequests =
        MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
            .apply { tryEmit(Unit) }

    override fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLocation(): Flow<LocationState> =
        refreshRequests
            .flatMapLatest {
                val access = accessChecker.currentAccess()
                when {
                    access.permission == LocationPermission.NONE -> flowOf(LocationState.PermissionRequired)
                    !access.isProviderEnabled -> flowOf(LocationState.ProviderDisabled)
                    else -> locationUpdates()
                }
            }
            .distinctUntilChanged { old, new ->
                // Keep showing the last fix while updates restart.
                old == new || (old is LocationState.Fix && new == LocationState.Locating)
            }

    private fun locationUpdates(): Flow<LocationState> =
        client.locationUpdates()
            .mapNotNull { update ->
                when (update) {
                    LocationUpdate.Started -> LocationState.Locating
                    is LocationUpdate.Reading -> update.toFixOrNull()
                }
            }
            .retryWhen { cause, _ ->
                if (cause is LocationClientException) {
                    emit(LocationState.ProviderDisabled)
                    delay(CLIENT_RETRY_DELAY_MILLIS)
                    true
                } else {
                    false
                }
            }
            .catch { cause ->
                if (cause !is SecurityException) throw cause
                emit(LocationState.PermissionRequired)
            }
            .onStart { emit(LocationState.Locating) }

    /** Drops readings that cannot be placed on the map or whose accuracy is unknown. */
    private fun LocationUpdate.Reading.toFixOrNull(): LocationState.Fix? {
        val accuracy = accuracyMeters
        val hasValidPosition = latitude in -90.0..90.0 && longitude in -180.0..180.0
        return if (accuracy != null && hasValidPosition) {
            LocationState.Fix(GeoPoint(latitude, longitude), accuracy, timestampMillis)
        } else {
            null
        }
    }

    internal companion object {
        const val CLIENT_RETRY_DELAY_MILLIS = 30_000L
    }
}
