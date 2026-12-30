package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.diagnosticKind
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.vehicles.LiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFeedEvent
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

// Digitransit asks clients of its other vehicle feed to wait this long instead of retrying at once.
internal const val RECONNECT_DELAY_MILLIS = 30_000L
internal const val SNAPSHOT_INTERVAL_MILLIS = 1_000L
internal const val NEARBY_RADIUS_METERS = 300

@Singleton
class DefaultLiveVehicleRepository @Inject internal constructor(
    private val vehicleSource: LiveVehicleRemoteSource,
    tripSource: VehicleTripRemoteSource,
    private val clock: DeviceClock,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    private val diagnostics: Diagnostics,
) : LiveVehicleRepository {
    /** Shared by all collectors, so they reuse each other's trips and respect the same request limits. */
    private val tripResolver = VehicleTripResolver(tripSource, clock, diagnostics)

    override fun observeNearbyVehicles(
        playerPositions: Flow<GeoPoint>,
        followedVehicles: Flow<Set<LiveVehicleId>>,
    ): Flow<LiveVehicles> = observe(
        combine(playerPositions, followedVehicles.distinctUntilChanged()) { player, followed ->
            val nearby = NetworkVehicleFilter.Around(player.latitude, player.longitude, NEARBY_RADIUS_METERS)
            if (followed.isEmpty()) nearby else NetworkVehicleFilter.AnyOf(followed.map { it.toFilter() } + nearby)
        },
    )

    override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> = observe(flowOf(id.toFilter()))

    private fun observe(filters: Flow<NetworkVehicleFilter>): Flow<LiveVehicles> = channelFlow {
        // Collected once here, so a reconnect starts from the latest filter.
        val latestFilter = MutableStateFlow<NetworkVehicleFilter?>(null)
        launch { filters.collect { latestFilter.value = it } }

        val tracker = LiveVehicleTracker()
        val tripLookups = tripResolver.lookupsFor(scope = this)
        fun updateTripLookups() = tripLookups.update(inUse = tracker.tripsInUse, remembered = tracker.rememberedTrips)

        // Merging handles one input at a time, so the tracker and the lookups need no locking.
        merge(
            ticks(),
            latestFilter.filterNotNull().map(Input::FilterChanged),
            feedInputs(latestFilter.filterNotNull()),
            tripLookups.finished.map(Input::TripLookupFinished),
        ).collect { input ->
            when (input) {
                is Input.FilterChanged -> tracker.onFilterChanged(input.filter, clock.elapsedMillis())
                is Input.ConnectionChanged -> {
                    tracker.isConnected = input.isConnected
                    diagnostics.log(DiagnosticEvent.VehicleFeed(input.isConnected, input.reason))
                }
                is Input.PositionReceived -> tracker.onPosition(
                    position = input.event.position,
                    nowMillis = clock.elapsedMillis(),
                    fallbackFilter = latestFilter.value,
                )
                is Input.TripLookupFinished -> {
                    tripLookups.onFinished(input.lookup)
                    tracker.rememberTrip(input.lookup.key, clock.elapsedMillis())
                    updateTripLookups()
                }
                Input.Tick -> {
                    tracker.removeStale(clock.elapsedMillis())
                    updateTripLookups()
                    send(tracker.snapshot(tripLookups::foundTrip))
                }
            }
        }
    }.distinctUntilChanged().conflate().flowOn(dispatcher)

    private fun ticks(): Flow<Input> = flow {
        while (true) {
            emit(Input.Tick)
            delay(SNAPSHOT_INTERVAL_MILLIS)
        }
    }

    private fun feedInputs(filters: Flow<NetworkVehicleFilter>): Flow<Input> = flow<Input> {
        filters.first()
        emitAll(
            vehicleSource.observeVehicles(filters).map { event ->
                when (event) {
                    NetworkVehicleFeedEvent.Connected -> Input.ConnectionChanged(isConnected = true)
                    is NetworkVehicleFeedEvent.PositionReceived -> Input.PositionReceived(event)
                }
            },
        )
    }.retryWhen { cause, _ ->
        if (cause is NetworkFailure) {
            emit(Input.ConnectionChanged(isConnected = false, reason = cause.diagnosticKind()))
            delay(RECONNECT_DELAY_MILLIS)
            true
        } else {
            false
        }
    }

    private sealed interface Input {
        data object Tick : Input

        data class FilterChanged(val filter: NetworkVehicleFilter) : Input

        data class ConnectionChanged(val isConnected: Boolean, val reason: String? = null) : Input

        data class PositionReceived(val event: NetworkVehicleFeedEvent.PositionReceived) : Input

        data class TripLookupFinished(val lookup: FinishedTripLookup) : Input
    }
}

private fun LiveVehicleId.toFilter() =
    NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = operatorId, vehicleNumber = vehicleNumber))
