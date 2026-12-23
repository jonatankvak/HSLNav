package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.vehicles.LiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFeedEvent
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTrip
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Digitransit asks clients of its other vehicle feed to wait this long instead of retrying at once.
internal const val RECONNECT_DELAY_MILLIS = 30_000L
internal const val SNAPSHOT_INTERVAL_MILLIS = 1_000L
private const val NEARBY_RADIUS_METERS = 300
private const val MAX_PARALLEL_TRIP_LOOKUPS = 4

@Singleton
class DefaultLiveVehicleRepository internal constructor(
    private val vehicleSource: LiveVehicleRemoteSource,
    private val tripSource: VehicleTripRemoteSource,
    private val clockMillis: () -> Long,
) : LiveVehicleRepository {
    @Inject
    constructor(
        vehicleSource: LiveVehicleRemoteSource,
        tripSource: VehicleTripRemoteSource,
    ) : this(vehicleSource, tripSource, System::currentTimeMillis)

    override fun observeNearbyVehicles(playerPositions: Flow<GeoPoint>): Flow<LiveVehicles> =
        observe(
            playerPositions.map {
                NetworkVehicleFilter.Around(it.latitude, it.longitude, NEARBY_RADIUS_METERS)
            },
        )

    override fun observeVehicle(id: LiveVehicleId): Flow<LiveVehicles> =
        observe(flowOf(NetworkVehicleFilter.Vehicle(NetworkVehicleId(id.operatorId, id.vehicleNumber))))

    private fun observe(filters: Flow<NetworkVehicleFilter>): Flow<LiveVehicles> = channelFlow {
        // Collected once here, so a reconnect starts from the latest filter.
        val latestFilter = MutableStateFlow<NetworkVehicleFilter?>(null)
        launch { filters.collect { latestFilter.value = it } }

        val tracker = LiveVehicleTracker()
        val tripResults = Channel<Input.TripLookedUp>(Channel.UNLIMITED)
        val lookupLimit = Semaphore(MAX_PARALLEL_TRIP_LOOKUPS)

        // Merging handles one input at a time, so the tracker needs no locking.
        merge(ticks(), feedInputs(latestFilter.filterNotNull()), tripResults.receiveAsFlow())
            .collect { input ->
                when (input) {
                    is Input.ConnectionChanged -> tracker.isConnected = input.isConnected
                    is Input.PositionReceived -> tracker.onPosition(input.event.position, clockMillis())
                    is Input.TripLookedUp -> tracker.onTripLookup(input.key, input.result)
                    Input.Tick -> {
                        val now = clockMillis()
                        tracker.removeStale(now)
                        tracker.takeTripsToLookUp(now).forEach { key ->
                            launch {
                                val result = lookupLimit.withPermit { lookUpTrip(key) }
                                tripResults.send(Input.TripLookedUp(key, result))
                            }
                        }
                        send(tracker.snapshot())
                    }
                }
            }
    }.distinctUntilChanged().conflate()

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
            emit(Input.ConnectionChanged(isConnected = false))
            delay(RECONNECT_DELAY_MILLIS)
            true
        } else {
            false
        }
    }

    private suspend fun lookUpTrip(key: NetworkTripKey): TripLookup = try {
        tripSource.findTrip(key)?.let { TripLookup.Found(it.toDomain(key)) } ?: TripLookup.Unavailable
    } catch (failure: NetworkFailure) {
        if (failure.isTemporary()) TripLookup.Failed(clockMillis()) else TripLookup.Unavailable
    } catch (_: IllegalArgumentException) {
        TripLookup.Unavailable
    }

    private sealed interface Input {
        data object Tick : Input

        data class ConnectionChanged(val isConnected: Boolean) : Input

        data class PositionReceived(val event: NetworkVehicleFeedEvent.PositionReceived) : Input

        data class TripLookedUp(val key: NetworkTripKey, val result: TripLookup) : Input
    }
}

private fun NetworkFailure.isTemporary(): Boolean =
    this is NetworkFailure.Transport || (this is NetworkFailure.Http && (statusCode == 429 || statusCode >= 500))

private fun NetworkVehicleTrip.toDomain(key: NetworkTripKey) = VehicleTrip(
    id = id,
    serviceDate = LocalDate.parse(key.serviceDate),
    stops = stops.map { VehicleTripStop(it.location.toDomain(), it.parentStation?.toDomain()) },
)
