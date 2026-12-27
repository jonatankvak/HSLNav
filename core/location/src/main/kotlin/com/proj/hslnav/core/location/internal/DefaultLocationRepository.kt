package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.LocationDiagnosticEvent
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
import kotlinx.coroutines.flow.asSharedFlow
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
    private val diagnostics =
        MutableSharedFlow<LocationDiagnosticEvent>(
            extraBufferCapacity = DIAGNOSTICS_BUFFER_CAPACITY,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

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

    override fun observeDiagnostics(): Flow<LocationDiagnosticEvent> = diagnostics.asSharedFlow()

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
                        !session.access.hasPermission -> {
                            emitStatus("permission_required")
                            flowOf(LocationState.PermissionRequired)
                        }
                        !session.access.isLocationEnabled -> {
                            emitStatus("provider_disabled")
                            flowOf(LocationState.ProviderDisabled)
                        }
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
                    emitStatus("client_error", cause.message)
                    emit(LocationState.ProviderDisabled)
                    awaitRetryEligibility()
                } else {
                    false
                }
            }
            .catch { cause ->
                if (cause !is SecurityException) throw cause
                needsRestart.set(true)
                emitStatus("permission_revoked", cause.message)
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
            emitStatus("updates_started", if (hasPrecisePermission) "precise" else "approximate")
            LocationState.Locating
        }
        is LocationClientEvent.AvailabilityChanged -> {
            emitStatus("availability_changed", "available=${event.isAvailable}")
            handleAvailabilityChange(event.isAvailable, needsRestart)
        }
        is LocationClientEvent.Reading -> event.toFixOrNull(
            hasPrecisePermission = hasPrecisePermission,
            allowMock = mockLocationPolicy.allowMockLocations(),
            onDiagnostic = diagnostics::tryEmit,
        )?.also {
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

    private fun emitStatus(kind: String, detail: String? = null) {
        diagnostics.tryEmit(
            LocationDiagnosticEvent.Status(
                recordedAtEpochMillis = System.currentTimeMillis(),
                kind = kind,
                detail = detail,
            ),
        )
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
        private const val DIAGNOSTICS_BUFFER_CAPACITY = 64
    }
}

private fun LocationClientEvent.Reading.toFixOrNull(
    hasPrecisePermission: Boolean,
    allowMock: Boolean,
    onDiagnostic: (LocationDiagnosticEvent) -> Unit,
): LocationState.Fix? {
    val rejectReason = rejectionReason(allowMock = allowMock)
    onDiagnostic(
        LocationDiagnosticEvent.Reading(
            recordedAtEpochMillis = System.currentTimeMillis(),
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracyMeters,
            fixTimestampMillis = timestampMillis,
            isMock = isMock,
            hasPrecisePermission = hasPrecisePermission,
            accepted = rejectReason == null,
            rejectReason = rejectReason,
        ),
    )
    return if (rejectReason == null) {
        LocationState.Fix(
            position = GeoPoint(latitude, longitude),
            accuracyMeters = requireNotNull(accuracyMeters),
            timestampMillis = timestampMillis,
            hasPrecisePermission = hasPrecisePermission,
        )
    } else {
        null
    }
}

private fun LocationClientEvent.Reading.rejectionReason(allowMock: Boolean): String? {
    val accuracy = accuracyMeters
    return when {
        isMock && !allowMock -> "mock_disallowed"
        accuracy == null || !accuracy.isFinite() || accuracy < 0f -> "invalid_accuracy"
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0 -> "invalid_coordinates"
        timestampMillis <= 0L -> "invalid_timestamp"
        else -> null
    }
}
