package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

internal class DefaultLocationRepository @Inject constructor(
    private val accessMonitor: LocationAccessMonitor,
    private val client: LocationClient,
) : LocationRepository {
    private val refreshCount = MutableStateFlow(0)

    override fun refresh() = refreshCount.update { it + 1 }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLocation(): Flow<LocationState> =
        combine(refreshCount, accessMonitor.providerChanges) { _, _ -> accessMonitor.currentAccess() }
            .distinctUntilChanged()
            .flatMapLatest { access ->
                when {
                    access.permission == LocationPermission.NONE -> flowOf(LocationState.PermissionRequired)
                    !access.isProviderEnabled -> flowOf(LocationState.ProviderDisabled)
                    else -> locationUpdates()
                }
            }
            .distinctUntilChanged()

    private fun locationUpdates(): Flow<LocationState> = flow {
        // Read when each attempt starts, so a refresh that races with a failure still retries.
        var refreshCountAtAttempt = refreshCount.value
        val attempts = flow<LocationState> {
            refreshCountAtAttempt = refreshCount.value
            var hasFix = false
            emitAll(
                client.locationUpdates().mapNotNull { update ->
                    when (update) {
                        LocationUpdate.Started -> LocationState.Locating.takeUnless { hasFix }
                        is LocationUpdate.Reading -> update.toFixOrNull()?.also { hasFix = true }
                    }
                },
            )
        }

        emit(LocationState.Locating)
        // A retry reports Locating only once updates start, so a missing provider does not flicker in the UI.
        emitAll(
            attempts.retryWhen { cause, _ ->
                when (cause) {
                    is SecurityException -> {
                        emit(LocationState.PermissionRequired)
                        awaitRefreshAfter(refreshCountAtAttempt)
                        true
                    }
                    is LocationClientException -> {
                        emit(LocationState.ProviderDisabled)
                        withTimeoutOrNull(CLIENT_RETRY_DELAY_MILLIS) {
                            awaitRefreshAfter(refreshCountAtAttempt)
                        }
                        true
                    }
                    else -> false
                }
            },
        )
    }

    private suspend fun awaitRefreshAfter(count: Int): Int = refreshCount.first { it != count }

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
