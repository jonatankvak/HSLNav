package com.proj.hslnav.fakeride

import android.util.Log
import com.proj.hslnav.core.common.coroutines.ApplicationScope
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
import com.proj.hslnav.core.location.FakeLocationOverride
import com.proj.hslnav.core.location.LocationState
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.LiveVehicles
import com.proj.hslnav.core.model.VehicleTrip
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Matches how often [com.proj.hslnav.core.location.LocationRepository] asks for a real fix. */
internal const val FIX_INTERVAL_MILLIS = 5_000L
private const val ACCURACY_METERS = 10f
private val SEARCH_TIMEOUT = 2.minutes

/** Some vehicles never get a trip, so the search cannot wait for all of them. */
private val OTHER_TRIPS_TIMEOUT = 10.seconds

/** Debug builds only: puts the player on a real vehicle that is running right now. */
@Singleton
class FakeRideController internal constructor(
    private val liveVehicles: LiveVehicleRepository,
    private val fakeLocation: FakeLocationOverride,
    private val scope: CoroutineScope,
    private val clockMillis: () -> Long,
    private val log: (String) -> Unit,
) {
    @Inject
    constructor(
        liveVehicles: LiveVehicleRepository,
        fakeLocation: FakeLocationOverride,
        @ApplicationScope scope: CoroutineScope,
    ) : this(
        liveVehicles = liveVehicles,
        fakeLocation = fakeLocation,
        scope = scope,
        clockMillis = System::currentTimeMillis,
        log = { Log.i("FakeRide", it) },
    )

    private var ride: Job? = null

    fun start(request: FakeRideRequest) = replaceRide {
        log("Looking for a vehicle: $request")
        val vehicle = findVehicle(request)
        val trip = vehicle?.trip
        if (trip == null) {
            log("Found no matching vehicle with a known trip. Try another mode, route or near.")
            stayInPlace()
        } else {
            log(
                "Following ${vehicle.mode} ${vehicle.routeName} (vehicle ${vehicle.id.toText()}), " +
                    "trip ${trip.id} with ${trip.stops.size} stops",
            )
            follow(vehicle.id, trip)
            log("The trip ended. Staying where it ended.")
            stayInPlace()
        }
    }

    /** Leaves the vehicle: the player stays at the current spot while the vehicle drives on. */
    fun getOff() = replaceRide {
        log(if (fakeLocation.fix.value == null) "Not on a vehicle." else "Got off. Staying here.")
        stayInPlace()
    }

    /** Goes back to the device's real location. */
    fun stop() = replaceRide {
        fakeLocation.clear()
        log("Stopped. Using the real location again.")
    }

    @Synchronized
    private fun replaceRide(block: suspend () -> Unit) {
        val previous = ride
        previous?.cancel()
        ride = scope.launch {
            // The old ride must not set another fix after this one starts.
            previous?.join()
            block()
        }
    }

    /** Keeps a player who is already in a fake place there during the search. */
    private suspend fun findVehicle(request: FakeRideRequest): LiveVehicle? = coroutineScope {
        launch { stayInPlace() }
        val candidates = request.vehicleId?.let(liveVehicles::observeVehicle)
            ?: liveVehicles.observeNearbyVehicles(flowOf(request.near))
        val matches = candidates.logConnectionChanges()
            .map { state -> state.vehicles.filter(request::matches) }
            .stateIn(this, SharingStarted.Eagerly, emptyList())
        longestRide(matches).also { coroutineContext.cancelChildren() }
    }

    /** Trips arrive a few at a time, so the first one is not always the one with the most stops left. */
    private suspend fun longestRide(matches: StateFlow<List<LiveVehicle>>): LiveVehicle? {
        val firstWithTrip = withTimeoutOrNull(SEARCH_TIMEOUT) {
            matches.first { it.withMostStopsLeft() != null }
        } ?: return null
        val allWithTrips = withTimeoutOrNull(OTHER_TRIPS_TIMEOUT) {
            matches.first { vehicles -> vehicles.all { it.trip != null } }
        }
        return (allWithTrips ?: matches.value).withMostStopsLeft() ?: firstWithTrip.withMostStopsLeft()
    }

    /** Returns when the vehicle starts another trip, or goes quiet after its last stop. */
    private suspend fun follow(id: LiveVehicleId, trip: VehicleTrip) {
        var lastSeen: LiveVehicle? = null
        var latest: LiveVehicle? = null
        liveVehicles.observeVehicle(id)
            .logConnectionChanges()
            .takeWhile { state ->
                val isRunning = !state.hasEnded(trip, lastSeen)
                lastSeen = state.vehicles.singleOrNull() ?: lastSeen
                isRunning
            }
            .conflate()
            .collect { state ->
                val vehicle = state.vehicles.singleOrNull()
                if (vehicle != null && vehicle.positionAtEpochMillis != latest?.positionAtEpochMillis) {
                    if (vehicle.nextStopId != latest?.nextStopId) log(vehicle.describeNextStop(trip))
                    latest = vehicle
                    setFix(vehicle.position, vehicle.positionAtEpochMillis)
                    delay(FIX_INTERVAL_MILLIS)
                }
            }
    }

    private fun Flow<LiveVehicles>.logConnectionChanges(): Flow<LiveVehicles> = flow {
        var wasConnected = false
        collect { state ->
            if (state.isConnected != wasConnected) {
                log(if (state.isConnected) "Connected to the live feed." else "Lost the live feed. Retrying.")
                wasConnected = state.isConnected
            }
            emit(state)
        }
    }

    private suspend fun stayInPlace() {
        while (true) {
            val position = fakeLocation.fix.value?.position ?: return
            setFix(position, clockMillis())
            delay(FIX_INTERVAL_MILLIS)
        }
    }

    private fun setFix(position: GeoPoint, atMillis: Long) =
        fakeLocation.set(LocationState.Fix(position, ACCURACY_METERS, atMillis))
}

private fun LiveVehicles.hasEnded(trip: VehicleTrip, lastSeen: LiveVehicle?): Boolean {
    val vehicle = vehicles.singleOrNull()
    return if (vehicle == null) {
        isConnected && lastSeen != null && lastSeen.nextStopId == null
    } else {
        vehicle.trip != null && vehicle.trip != trip
    }
}

private fun List<LiveVehicle>.withMostStopsLeft(): LiveVehicle? =
    filter { it.trip != null }.maxByOrNull { it.stopsLeft() }

private fun LiveVehicle.stopsLeft(): Int {
    val stops = trip?.stops.orEmpty()
    val nextIndex = stops.indexOfFirst { it.location.id == nextStopId }
    return if (nextIndex < 0) 0 else stops.size - nextIndex
}

private fun LiveVehicle.describeNextStop(trip: VehicleTrip): String {
    val index = trip.stops.indexOfFirst { it.location.id == nextStopId }
    return if (index < 0) {
        "Next stop: ${nextStopId ?: "none, the last stop was passed"}"
    } else {
        "Next stop: ${trip.stops[index].location.name} (${index + 1} of ${trip.stops.size})"
    }
}

private fun LiveVehicleId.toText() = "$operatorId/$vehicleNumber"
