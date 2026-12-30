package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.rides.RideLimits
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.PlayerFix
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/** About as often as a new location arrives. */
internal const val MATCH_INTERVAL_MILLIS = 5_000L

/** Vehicles are asked for within 300 meters, so a location this inaccurate cannot say where. */
private const val MAX_NEARBY_ACCURACY_METERS = 500f

private const val GOOD_ACCURACY_METERS = 25f

internal class DefaultOngoingJourneyRepository @Inject constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val locations: LocationRepository,
    private val liveVehicles: LiveVehicleRepository,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
) : OngoingJourneyRepository {
    private val running = Mutex()
    private var lastLocationQuality: DiagnosticEvent.LocationQuality? = null

    override val state: StateFlow<OngoingJourneyState> = session.state

    override suspend fun start(): Result<Unit> = try {
        val id = UUID.randomUUID().toString()
        if (session.begin(OngoingJourneyLog(id = id, startedAtEpochMillis = clock.nowMillis()))) {
            diagnostics.log(DiagnosticEvent.JourneyStarted(id))
        }
        Result.success(Unit)
    } catch (failure: SQLException) {
        diagnostics.report(failure)
        Result.failure(failure)
    }

    override suspend fun finish() {
        session.edit { log ->
            if (finishTracking(atMillis = clock.nowMillis())) {
                diagnostics.log(DiagnosticEvent.JourneyFinished(log.id, isAutomatic = false))
            }
        }
    }

    override suspend fun answer(rideStartedAtEpochMillis: Long, vehicleIds: List<LiveVehicleId>) {
        verifier.answer(rideStartedAtEpochMillis, vehicleIds)
    }

    override suspend fun dismiss() {
        session.edit {
            if (session.phase == OngoingJourneyPhase.ENDED) delete()
        }
    }

    override suspend fun run() = runOnce {
        if (session.phase == OngoingJourneyPhase.TRACKING) track()
        if (session.phase == OngoingJourneyPhase.VERIFYING) verifier.verify()
    }

    override suspend fun verify() = runOnce {
        if (session.phase == OngoingJourneyPhase.VERIFYING) verifier.verify()
    }

    private suspend fun runOnce(block: suspend () -> Unit) {
        // Before the lock, so that the state is known even when this returns at once.
        session.ensureLoaded()
        if (!running.tryLock()) return
        try {
            block()
        } finally {
            running.unlock()
        }
    }

    private suspend fun track() = coroutineScope {
        val monitor = session.edit { log -> FeedMonitor(log, clock.nowMillis()) } ?: return@coroutineScope
        val positions = MutableSharedFlow<GeoPoint>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        session.edit { log -> log.lastFix }?.let { positions.tryEmit(it.position) }
        val followed = MutableStateFlow(emptySet<LiveVehicleId>())
        launch {
            locations.observeLocation().collect { location ->
                onLocation(location)
                if (location is LocationState.Fix && location.accuracyMeters <= MAX_NEARBY_ACCURACY_METERS) {
                    positions.emit(location.position)
                }
            }
        }
        launch {
            liveVehicles.observeNearbyVehicles(positions, followed).collect { session.onVehicles(it, monitor, clock) }
        }
        while (session.phase == OngoingJourneyPhase.TRACKING) {
            withTimeoutOrNull(MATCH_INTERVAL_MILLIS) {
                session.state.first { it.journeyOrNull?.phase != OngoingJourneyPhase.TRACKING }
            }
            session.saveSteps(monitor, awaited = followed.value, clock, diagnostics)
            if (session.phase != OngoingJourneyPhase.TRACKING) break
            verifier.match()?.let { snapshot ->
                followed.value = snapshot.matches.vehiclesToFollow
                onMatches(snapshot)
            }
        }
        coroutineContext.cancelChildren()
    }

    private suspend fun onLocation(location: LocationState) = session.edit { log ->
        if (location is LocationState.Fix) {
            val fix = PlayerFix(location.position, location.accuracyMeters, location.timestampMillis)
            if (log.addFix(fix)) saver.add(fix)
        }
        val quality = location.toQuality(log.id)
        if (quality != lastLocationQuality) {
            lastLocationQuality = quality
            diagnostics.log(quality)
        }
        update { it.copy(location = location.toStatus(), path = log.toPath(it.rides)) }
    }

    private suspend fun onMatches(snapshot: MatchedSnapshot) = session.edit { log ->
        if (session.phase != OngoingJourneyPhase.TRACKING || !snapshot.isCurrentFor(log)) return@edit
        val matches = snapshot.matches
        val now = clock.nowMillis()
        val needed = matches.vehiclesToFollow +
            matches.rides.flatMap { ride -> ride.options.mapNotNull { it.vehicle?.id } } +
            matches.rejected.mapNotNull { it.vehicle?.id }
        log.forgetVehicles(needed, now)
        publish(snapshot)
        if (log.toRideLog(now).endsByItself(matches, log.startedAtEpochMillis)) {
            val endAt = matches.rides.maxOfOrNull { it.endedAtEpochMillis } ?: now
            if (finishTracking(atMillis = endAt)) {
                diagnostics.log(DiagnosticEvent.JourneyFinished(log.id, isAutomatic = true))
            }
        }
    }
}

private fun LocationState.toStatus(): PlayerLocationStatus = when (this) {
    LocationState.PermissionRequired -> PlayerLocationStatus.PERMISSION_REQUIRED
    LocationState.ProviderDisabled -> PlayerLocationStatus.TURNED_OFF
    LocationState.Locating -> PlayerLocationStatus.LOCATING
    is LocationState.Fix ->
        if (hasPrecisePermission) PlayerLocationStatus.AVAILABLE else PlayerLocationStatus.APPROXIMATE_ONLY
}

/** Only a rough accuracy, because it is enough to see that the phone could not locate itself. */
private fun LocationState.toQuality(journeyId: String) = DiagnosticEvent.LocationQuality(
    journeyId = journeyId,
    status = toStatus().name,
    accuracy = (this as? LocationState.Fix)?.accuracyMeters?.let { meters ->
        when {
            meters <= GOOD_ACCURACY_METERS -> "good"
            meters <= RideLimits.MAX_ACCURACY_METERS -> "usable"
            else -> "too_inaccurate"
        }
    },
)
