package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/** About as often as a new location arrives. */
private const val MATCH_INTERVAL_MILLIS = 5_000L

private const val CHECK_FEED_MILLIS = 1_000L

/** Vehicles are asked for within 300 meters, so a location this inaccurate cannot say where. */
private const val MAX_NEARBY_ACCURACY_METERS = 500f

/**
 * Decides when things happen: it keeps the location and vehicle streams open, matches every few seconds,
 * and waits for vehicles that are still needed at the end. [OngoingJourneyJournal] decides everything else.
 */
// These are all outside this package. The journal belongs to this class alone.
@Suppress("LongParameterList")
internal class DefaultOngoingJourneyRepository @Inject constructor(
    store: OngoingJourneyStore,
    journeys: JourneyDurableStore,
    private val locations: LocationRepository,
    private val liveVehicles: LiveVehicleRepository,
    clock: DeviceClock,
    diagnostics: Diagnostics,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
    @ApplicationScope applicationScope: CoroutineScope,
) : OngoingJourneyRepository {
    private val journal = OngoingJourneyJournal(store, journeys, clock, diagnostics, dispatcher, applicationScope)
    private val running = Mutex()

    override val state: StateFlow<OngoingJourneyState> = journal.state

    private val phase: OngoingJourneyPhase? get() = state.value.journeyOrNull?.phase

    override suspend fun start(): Result<Unit> = journal.begin()

    override suspend fun finish() = journal.finish()

    override suspend fun answer(rideStartedAtEpochMillis: Long, choice: VehicleChoice) =
        journal.answer(rideStartedAtEpochMillis, choice)

    override suspend fun dismiss() = journal.dismiss()

    override suspend fun run() = runOnce {
        if (phase is OngoingJourneyPhase.Tracking) track()
        if (phase is OngoingJourneyPhase.Verifying) verifyRides()
    }

    override suspend fun verify() = runOnce {
        if (phase is OngoingJourneyPhase.Verifying) verifyRides()
    }

    private suspend fun runOnce(block: suspend () -> Unit) {
        // Before the lock, so that the state is known even when this returns at once.
        journal.saveWhatIsMissing()
        if (!running.tryLock()) return
        try {
            block()
        } finally {
            running.unlock()
        }
    }

    private suspend fun track() = coroutineScope {
        val positions = MutableSharedFlow<GeoPoint>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        journal.openFeed()?.let(positions::tryEmit)
        val followed = MutableStateFlow(emptySet<LiveVehicleId>())
        val locationRecording = launch {
            locations.observeLocation().collect { location ->
                journal.addLocation(location)
                if (location is LocationState.Fix && location.accuracyMeters <= MAX_NEARBY_ACCURACY_METERS) {
                    positions.emit(location.position)
                }
            }
        }
        val vehicleRecording = launch {
            liveVehicles.observeNearbyVehicles(positions, followed).collect(journal::addVehicles)
        }
        do {
            withTimeoutOrNull(MATCH_INTERVAL_MILLIS) {
                state.first { it.journeyOrNull?.phase !is OngoingJourneyPhase.Tracking }
            }
            followed.value = journal.showRides(followed.value)
        } while (phase is OngoingJourneyPhase.Tracking)
        vehicleRecording.cancel()
        locationRecording.cancel()
    }

    /** Leaves the phase at [OngoingJourneyPhase.Verifying] while a **Pending Ride** needs the internet. */
    private suspend fun verifyRides() = coroutineScope {
        val search = journal.settleRides() ?: return@coroutineScope
        val vehicleRecording = launch {
            liveVehicles.observeNearbyVehicles(flowOf(search.position), flowOf(search.vehicles))
                .collect(journal::addVehicles)
        }
        do delay(CHECK_FEED_MILLIS) while (journal.settleRides(search) != null)
        vehicleRecording.cancel()
    }
}
