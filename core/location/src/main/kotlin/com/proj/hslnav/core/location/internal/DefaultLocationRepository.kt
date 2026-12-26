package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn

internal class DefaultLocationRepository internal constructor(
    private val accessChecker: LocationAccessChecker,
    private val client: LocationClient,
    private val mockLocationPolicy: MockLocationPolicy,
    sharingScope: CoroutineScope,
) : LocationRepository {
    @Inject
    constructor(
        accessChecker: LocationAccessChecker,
        client: LocationClient,
        mockLocationPolicy: MockLocationPolicy,
    ) : this(
        accessChecker = accessChecker,
        client = client,
        mockLocationPolicy = mockLocationPolicy,
        sharingScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    private val refreshRequests =
        MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val sharedLocation: Flow<LocationState> = createUpstreamFlow()
        .shareIn(
            scope = sharingScope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 0L,
                replayExpirationMillis = 0L,
            ),
            replay = 1,
        )

    override fun refresh() {
        refreshRequests.tryEmit(Unit)
    }

    override fun hasPrecisePermission(): Boolean = accessChecker.hasPrecisePermission()

    override fun observeLocation(): Flow<LocationState> = sharedLocation

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun createUpstreamFlow(): Flow<LocationState> = flow {
        val needsRestart = AtomicBoolean(false)
        var activeAccess: AccessState? = null
        var generation = 0L

        val sessions = refreshRequests
            .onSubscription { emit(Unit) }
            .mapNotNull {
                val nextAccess = currentAccessState()
                val wasRestartNeeded = needsRestart.getAndSet(false)
                val shouldRestart = activeAccess == null || nextAccess != activeAccess || wasRestartNeeded
                if (shouldRestart) {
                    activeAccess = nextAccess
                    generation += 1
                    Session(nextAccess, generation)
                } else {
                    null
                }
            }

        emitAll(
            sessions
                .flatMapLatest { session ->
                    when {
                        !session.access.hasPermission -> flowOf(LocationState.PermissionRequired)
                        !session.access.isLocationEnabled -> flowOf(LocationState.ProviderDisabled)
                        else -> locationUpdates(
                            hasPrecisePermission = session.access.hasPrecisePermission,
                            needsRestart = needsRestart,
                        )
                    }
                }
                .distinctUntilChanged { old, new ->
                    // Keep showing the last fix while updates restart or recover from brief signal loss.
                    old == new || (old is LocationState.Fix && new == LocationState.Locating)
                },
        )
    }

    private fun currentAccessState() = AccessState(
        hasPermission = accessChecker.hasPermission(),
        hasPrecisePermission = accessChecker.hasPrecisePermission(),
        isLocationEnabled = accessChecker.isLocationEnabled(),
    )

    private fun locationUpdates(
        hasPrecisePermission: Boolean,
        needsRestart: AtomicBoolean,
    ): Flow<LocationState> =
        client.locationUpdates()
            .mapNotNull { event ->
                mapClientEvent(event, hasPrecisePermission, needsRestart)
            }
            .retryWhen { cause, _ ->
                if (cause is LocationClientException) {
                    needsRestart.set(true)
                    emit(LocationState.ProviderDisabled)
                    awaitRetryEligibility()
                } else {
                    false
                }
            }
            .catch { cause ->
                if (cause !is SecurityException) throw cause
                needsRestart.set(true)
                emit(LocationState.PermissionRequired)
            }
            .onStart { emit(LocationState.Locating) }

    private fun mapClientEvent(
        event: LocationClientEvent,
        hasPrecisePermission: Boolean,
        needsRestart: AtomicBoolean,
    ): LocationState? = when (event) {
        LocationClientEvent.Started -> {
            needsRestart.set(false)
            LocationState.Locating
        }
        is LocationClientEvent.AvailabilityChanged -> handleAvailabilityChange(event.isAvailable, needsRestart)
        is LocationClientEvent.Reading -> event.toFixOrNull(hasPrecisePermission)?.also {
            needsRestart.set(false)
        }
    }

    private fun handleAvailabilityChange(
        isAvailable: Boolean,
        needsRestart: AtomicBoolean,
    ): LocationState? = when {
        !isAvailable && !accessChecker.isLocationEnabled() -> {
            needsRestart.set(true)
            LocationState.ProviderDisabled
        }
        isAvailable && accessChecker.isLocationEnabled() -> {
            needsRestart.set(false)
            LocationState.Locating
        }
        else -> null
    }

    private suspend fun awaitRetryEligibility(): Boolean {
        while (true) {
            delay(CLIENT_RETRY_DELAY_MILLIS)
            if (!accessChecker.hasPermission()) {
                // Throw SecurityException so downstream .catch emits PermissionRequired without rethrowing
                // LocationClientException and tearing down the shared upstream flow.
                throw SecurityException("Location permission was revoked while awaiting client retry.")
            }
            if (accessChecker.isLocationEnabled()) {
                return true
            }
        }
    }

    /** Drops readings that are mock (when disallowed), malformed, or missing valid accuracy/time. */
    private fun LocationClientEvent.Reading.toFixOrNull(hasPrecisePermission: Boolean): LocationState.Fix? {
        if (isMock && !mockLocationPolicy.allowMockLocations()) return null
        val accuracy = accuracyMeters
        val hasValidAccuracy = accuracy != null && accuracy.isFinite() && accuracy >= 0f
        val hasValidPosition = latitude in -90.0..90.0 && longitude in -180.0..180.0
        return if (hasValidAccuracy && hasValidPosition && timestampMillis > 0L) {
            LocationState.Fix(
                position = GeoPoint(latitude, longitude),
                accuracyMeters = accuracy,
                timestampMillis = timestampMillis,
                hasPrecisePermission = hasPrecisePermission,
            )
        } else {
            null
        }
    }

    private data class AccessState(
        val hasPermission: Boolean,
        val hasPrecisePermission: Boolean,
        val isLocationEnabled: Boolean,
    )

    private data class Session(
        val access: AccessState,
        val generation: Long,
    )

    internal companion object {
        const val CLIENT_RETRY_DELAY_MILLIS = 30_000L
    }
}
