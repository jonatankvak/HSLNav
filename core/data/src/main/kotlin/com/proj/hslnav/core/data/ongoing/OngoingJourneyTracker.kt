package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.RideStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/** About as often as a new location arrives. */
internal const val MATCH_INTERVAL_MILLIS = 5_000L

/** Vehicles are asked for within 300 meters, so a location this inaccurate cannot say where. */
private const val MAX_NEARBY_ACCURACY_METERS = 500f

/** Records the **Ongoing Journey** while [run] is running, and then verifies it. */
@Singleton
class OngoingJourneyTracker @Inject internal constructor(
    private val session: OngoingJourneySession,
    private val verifier: OngoingJourneyVerifier,
    private val locations: LocationRepository,
    private val liveVehicles: LiveVehicleRepository,
    private val clock: OngoingJourneyClock,
    private val fieldRecorder: FieldRecorder,
) {
    internal constructor(
        session: OngoingJourneySession,
        verifier: OngoingJourneyVerifier,
        locations: LocationRepository,
        liveVehicles: LiveVehicleRepository,
        clock: OngoingJourneyClock,
    ) : this(session, verifier, locations, liveVehicles, clock, NoOpFieldRecorder)
    private val running = Mutex()

    /** Reads the saved **Ongoing Journey**. Call it when the app starts. */
    suspend fun load() = session.load()

    /**
     * Returns once the **Ongoing Journey** has ended, needs an answer from the player, or needs the
     * internet. In the last case [run] has to be called again later. Returns at once when it is
     * already running.
     */
    suspend fun run() = runOnce {
        if (session.phase == OngoingJourneyPhase.TRACKING) track()
        if (session.phase == OngoingJourneyPhase.VERIFYING) verifier.verify()
    }

    /** Like [run], but never records anything, so it needs no foreground service. */
    suspend fun verify() = runOnce {
        if (session.phase == OngoingJourneyPhase.VERIFYING) verifier.verify()
    }

    /**
     * Recomputes pending **VehicleQuestions** locally from saved Room data without waiting on the
     * network, so a background notification answer works even after process death.
     */
    suspend fun refreshLocalQuestions() {
        session.load()
        if (session.phase == null || session.phase == OngoingJourneyPhase.ENDED) return
        val matches = verifier.match() ?: return
        session.edit {
            if (session.phase == OngoingJourneyPhase.ENDED) return@edit
            publish(matches)
            val isPending = matches.rides.any { it.status == RideStatus.PENDING }
            if (session.phase == OngoingJourneyPhase.VERIFYING && !isPending) {
                val verifiedQuestions = session.state.value.journeyOrNull?.rides
                    ?.filter { it.status == RideStatus.VERIFIED }
                    ?.questions()
                    .orEmpty()
                if (verifiedQuestions.isNotEmpty()) {
                    update { it.copy(phase = OngoingJourneyPhase.ASKING, questions = verifiedQuestions) }
                }
            }
        }
    }

    private suspend fun runOnce(block: suspend () -> Unit) {
        // Before the lock, so that the state is known even when this returns at once.
        session.load()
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
            session.saveSteps(monitor, awaited = followed.value, clock, fieldRecorder)
            if (session.phase != OngoingJourneyPhase.TRACKING) break
            verifier.match()?.let { matches ->
                followed.value = matches.vehiclesToFollow
                onMatches(matches)
            }
        }
        coroutineContext.cancelChildren()
    }

    private suspend fun onLocation(location: LocationState) = session.edit { log ->
        if (location is LocationState.Fix) {
            val fix = PlayerFix(location.position, location.accuracyMeters, location.timestampMillis)
            if (log.addFix(fix)) saver.add(fix)
        }
        update { it.copy(location = location.toStatus(), path = log.toPath(it.rides)) }
    }

    private suspend fun onMatches(matches: RideMatches) = session.edit { log ->
        if (session.phase != OngoingJourneyPhase.TRACKING) return@edit
        val now = clock.nowMillis()
        val needed = matches.vehiclesToFollow +
            matches.rides.flatMap { ride -> ride.options.mapNotNull { it.vehicle?.id } } +
            matches.rejected.mapNotNull { it.vehicle?.id }
        log.forgetVehicles(needed, now)
        publish(matches)
        if (log.toRideLog(now).endsByItself(matches, log.startedAtEpochMillis)) {
            val endAt = matches.rides.maxOfOrNull { it.endedAtEpochMillis } ?: now
            fieldRecorder.record(
                FieldRecordingEvent.OngoingEvent(
                    ts = now,
                    journeyId = log.id,
                    action = "auto_end",
                    phase = OngoingJourneyPhase.VERIFYING.name,
                    detail = "endAt=$endAt,rides=${matches.rides.size}",
                ),
                flushImmediately = true,
            )
            finishTracking(atMillis = endAt)
        }
    }
}

internal suspend fun OngoingJourneySession.onVehicles(
    vehicles: LiveVehicles,
    monitor: FeedMonitor,
    clock: OngoingJourneyClock,
) = edit { log ->
    saver.add(log.addSightings(vehicles.vehicles, clock.nowMillis()))
    monitor.onConnection(vehicles.isConnected, clock.nowMillis())
    update { journey ->
        journey.copy(currentVehicle = journey.currentVehicle?.let { log.lastSighting(it.id) })
    }
}

internal suspend fun OngoingJourneySession.saveSteps(
    monitor: FeedMonitor,
    awaited: Set<LiveVehicleId>,
    clock: OngoingJourneyClock,
    fieldRecorder: FieldRecorder = NoOpFieldRecorder,
) = edit { log ->
    val previousPeriods = log.offlinePeriods
    val previousOffline = log.isOffline
    saver.flush(log.id)
    monitor.update(awaited, clock.nowMillis())
    saver.saveOfflinePeriods(log)
    val nowOffline = log.isOffline && !monitor.isConnected
    if (log.offlinePeriods != previousPeriods || log.isOffline != previousOffline) {
        val latest = log.offlinePeriods.lastOrNull()
        fieldRecorder.record(
            FieldRecordingEvent.OfflinePeriod(
                ts = clock.nowMillis(),
                journeyId = log.id,
                isOffline = nowOffline,
                startedAtMs = latest?.startedAtEpochMillis,
                endedAtMs = latest?.endedAtEpochMillis,
                periodCount = log.offlinePeriods.size,
            ),
            flushImmediately = true,
        )
    }
    update { it.copy(isOffline = nowOffline) }
}

private fun LocationState.toStatus(): PlayerLocationStatus = when (this) {
    LocationState.PermissionRequired -> PlayerLocationStatus.PERMISSION_REQUIRED
    LocationState.ProviderDisabled -> PlayerLocationStatus.TURNED_OFF
    LocationState.Locating -> PlayerLocationStatus.LOCATING
    is LocationState.Fix ->
        if (hasPrecisePermission) PlayerLocationStatus.AVAILABLE else PlayerLocationStatus.APPROXIMATE_ONLY
}
