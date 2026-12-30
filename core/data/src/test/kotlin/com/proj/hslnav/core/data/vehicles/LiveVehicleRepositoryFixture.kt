package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.vehicles.LiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.NetworkPositionSource
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFeedEvent
import com.proj.hslnav.core.network.vehicles.NetworkVehicleFilter
import com.proj.hslnav.core.network.vehicles.NetworkVehicleId
import com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTrip
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTripStop
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import com.proj.hslnav.core.testing.fakes.FakeClock
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent

/** A repository on fake remote sources in virtual time, and what its collectors received. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class LiveVehicleRepositoryFixture {
    protected val feed = FakeLiveVehicleRemoteSource()
    protected val trips = FakeVehicleTripRemoteSource()
    protected val playerPositions = MutableSharedFlow<GeoPoint>(replay = 1)
    protected val states = mutableListOf<LiveVehicles>()
    protected val diagnostics = FakeDiagnostics()

    protected fun TestScope.repository() = DefaultLiveVehicleRepository(
        vehicleSource = feed,
        tripSource = trips,
        clock = FakeClock(elapsed = { currentTime }, now = { STARTED_AT }),
        dispatcher = StandardTestDispatcher(testScheduler),
        diagnostics = diagnostics,
    )

    protected suspend fun TestScope.collectNearby() {
        playerPositions.emit(HELSINKI)
        collect(repository().observeNearbyVehicles(playerPositions))
        settle()
    }

    protected fun TestScope.collect(flow: Flow<LiveVehicles>): Job =
        backgroundScope.launch { flow.collect(states::add) }.also { runCurrent() }

    /** Starts a new collector for one vehicle and reports that vehicle to it. */
    protected fun TestScope.observeOne(repository: LiveVehicleRepository, vehicleNumber: Int): Job {
        val collection = collect(repository.observeVehicle(LiveVehicleId(40, vehicleNumber)))
        feed.connect()
        reportVehicles(listOf(vehicleNumber))
        settle()
        return collection
    }

    /** Each vehicle runs its own trip, whose departure is the vehicle number. */
    protected fun reportVehicles(vehicleNumbers: Iterable<Int>) {
        vehicleNumbers.forEach { feed.report(position(vehicleNumber = it, departureSeconds = it)) }
    }

    /** Two snapshots: one starts the trip lookups and the next one shows them. */
    protected fun TestScope.settle() {
        advanceTimeBy(SETTLE_MILLIS)
        runCurrent()
    }

    protected fun position(
        vehicleNumber: Int = 446,
        latitude: Double = 60.17,
        longitude: Double = 24.94,
        recordedAt: Long = 1,
        serviceDate: String = "2026-12-23",
        departureSeconds: Int = 76_800,
    ) = NetworkVehiclePosition(
        vehicleId = NetworkVehicleId(40, vehicleNumber),
        mode = NetworkTransitMode.TRAM,
        routeName = "3",
        tripKey = NetworkTripKey("HSL:1003", 1, serviceDate, departureSeconds),
        latitude = latitude,
        longitude = longitude,
        source = NetworkPositionSource.GPS,
        recordedAtEpochMillis = recordedAt,
        currentStopId = null,
        nextStopId = "HSL:2",
    )

    protected companion object {
        const val SETTLE_MILLIS = 2 * SNAPSHOT_INTERVAL_MILLIS

        /** 27 December 2026. */
        const val STARTED_AT = 1_798_329_600_000L
        val HELSINKI = GeoPoint(60.17, 24.94)

        /** About 700 m north of [HELSINKI], beyond the 600 m exit radius. */
        const val OUTSIDE_EXIT_RADIUS = 60.1763
    }
}

class FakeLiveVehicleRemoteSource : LiveVehicleRemoteSource {
    private var events = Channel<NetworkVehicleFeedEvent>(Channel.UNLIMITED)
    val filters = mutableListOf<NetworkVehicleFilter>()
    var connectionCount = 0
        private set
    var openConnections = 0
        private set

    override fun observeVehicles(filters: Flow<NetworkVehicleFilter>): Flow<NetworkVehicleFeedEvent> = channelFlow {
        connectionCount += 1
        openConnections += 1
        events = Channel(Channel.UNLIMITED)
        coroutineScope {
            launch { filters.collect(this@FakeLiveVehicleRemoteSource.filters::add) }
            for (event in events) send(event)
        }
    }.onCompletion { openConnections -= 1 }

    fun connect() {
        events.trySend(NetworkVehicleFeedEvent.Connected)
    }

    fun report(position: NetworkVehiclePosition) {
        events.trySend(NetworkVehicleFeedEvent.PositionReceived(position))
    }

    fun lose() {
        events.close(NetworkFailure.Transport(IOException("connection lost")))
    }
}

class FakeVehicleTripRemoteSource : VehicleTripRemoteSource {
    val requests = mutableListOf<NetworkTripKey>()
    var failure: Throwable? = null
    var returnNull = false
    var gate: CompletableDeferred<Unit>? = null
    var inFlight = 0
        private set
    var maxObservedInFlight = 0
        private set

    override suspend fun findTrip(key: NetworkTripKey): NetworkVehicleTrip? {
        requests += key
        inFlight += 1
        maxObservedInFlight = maxOf(maxObservedInFlight, inFlight)
        try {
            gate?.await()
            failure?.let { throw it }
            if (returnNull) return null
            return NetworkVehicleTrip(
                id = "trip-${key.departureSeconds}",
                stops = listOf("HSL:1", "HSL:2", "HSL:3").map { id ->
                    NetworkVehicleTripStop(
                        location = NetworkTransitLocation(
                            id = id,
                            name = "Stop $id",
                            latitude = 60.17,
                            longitude = 24.94,
                            kind = NetworkTransitLocationKind.STOP,
                            modes = setOf(NetworkTransitMode.TRAM),
                        ),
                        parentStation = null,
                    )
                },
            )
        } finally {
            inFlight -= 1
        }
    }
}
