package com.proj.hslnav.core.data.vehicles

import android.os.SystemClock
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.data.recording.diagnosticSummary
import com.proj.hslnav.core.data.recording.sanitizeDiagnosticDetail
import com.proj.hslnav.core.data.recording.toRecordedStops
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
import java.time.DateTimeException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Digitransit asks clients of its other vehicle feed to wait this long instead of retrying at once.
internal const val RECONNECT_DELAY_MILLIS = 30_000L
internal const val SNAPSHOT_INTERVAL_MILLIS = 1_000L
internal const val NEARBY_RADIUS_METERS = 300
internal const val MAX_PARALLEL_TRIP_LOOKUPS = 4
internal const val MAX_FOUND_TRIPS = 200
internal const val MAX_RATE_LIMIT_COOLDOWN_MILLIS = 300_000L
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val MILLIS_PER_SECOND = 1_000L

@Singleton
class DefaultLiveVehicleRepository internal constructor(
    private val vehicleSource: LiveVehicleRemoteSource,
    private val tripSource: VehicleTripRemoteSource,
    private val clockMillis: () -> Long,
    private val dispatcher: CoroutineDispatcher,
    private val fieldRecorder: FieldRecorder = NoOpFieldRecorder,
    private val wallClockMillis: () -> Long = System::currentTimeMillis,
) : LiveVehicleRepository {
    @Inject
    constructor(
        vehicleSource: LiveVehicleRemoteSource,
        tripSource: VehicleTripRemoteSource,
        fieldRecorder: FieldRecorder,
        @DefaultDispatcher dispatcher: CoroutineDispatcher,
    ) : this(
        vehicleSource = vehicleSource,
        tripSource = tripSource,
        clockMillis = SystemClock::elapsedRealtime,
        dispatcher = dispatcher,
        fieldRecorder = fieldRecorder,
    )

    /** Shared across all collectors so switching nearby <-> single vehicle honors rate limits and caps. */
    private val lookupLimit = Semaphore(MAX_PARALLEL_TRIP_LOOKUPS)
    private val rateLimitedUntil = AtomicLong(0L)

    /** Shared for the same reason, and because vehicles often leave the area and come back later. */
    private val foundTrips = FoundTripCache(MAX_FOUND_TRIPS)

    /** Another collector may already be asking for the same trip. If it finds the trip, one request is enough. */
    private val lookups = OneAtATime<NetworkTripKey>()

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
        val tripResults = Channel<Input.TripLookedUp>(Channel.UNLIMITED)
        var inFlightLookups = 0

        fun launchPendingLookups(now: Long) {
            tracker.useKnownTrips(now, foundTrips::get).forEach { (key, trip) ->
                recordTripLookup(key, TripLookup.Found(trip, isReused = true))
            }
            val availableSlots = MAX_PARALLEL_TRIP_LOOKUPS - inFlightLookups
            if (availableSlots <= 0) return
            tracker.takeTripsToLookUp(
                nowMillis = now,
                maxCount = availableSlots,
                sharedRateLimitedUntilMillis = rateLimitedUntil.get(),
            ).forEach { key ->
                inFlightLookups += 1
                launch {
                    val result = lookups.run(key) {
                        foundTrips[key]?.let { TripLookup.Found(it, isReused = true) }
                            ?: lookupLimit.withPermit { lookUpTrip(key) }
                    }
                    tripResults.send(Input.TripLookedUp(key, result))
                }
            }
        }

        // Merging handles one input at a time, so the tracker needs no locking.
        merge(
            ticks(),
            latestFilter.filterNotNull().map(Input::FilterChanged),
            feedInputs(latestFilter.filterNotNull()),
            tripResults.receiveAsFlow(),
        ).collect { input ->
            when (input) {
                is Input.FilterChanged -> {
                    tracker.onFilterChanged(input.filter, clockMillis())
                    fieldRecorder.record(
                        FieldRecordingEvent.VehicleFeed(
                            ts = wallClockMillis(),
                            event = "filter_changed",
                            detail = input.filter.describeForLog(),
                        ),
                    )
                }
                is Input.ConnectionChanged -> {
                    tracker.isConnected = input.isConnected
                    fieldRecorder.record(
                        FieldRecordingEvent.VehicleFeed(
                            ts = wallClockMillis(),
                            event = if (input.isConnected) "connected" else "disconnected",
                            detail = input.reason,
                        ),
                        flushImmediately = true,
                    )
                }
                is Input.PositionReceived -> {
                    val pos = input.event.position
                    tracker.onPosition(
                        position = pos,
                        nowMillis = clockMillis(),
                        fallbackFilter = latestFilter.value,
                    )
                    fieldRecorder.record(pos.toRecordingEvent(wallClockMillis()))
                }
                is Input.TripLookedUp -> {
                    inFlightLookups = (inFlightLookups - 1).coerceAtLeast(0)
                    tracker.onTripLookup(input.key, input.result, clockMillis())
                    recordTripLookup(input.key, input.result)
                    launchPendingLookups(clockMillis())
                }
                Input.Tick -> {
                    val now = clockMillis()
                    tracker.removeStale(now)
                    launchPendingLookups(now)
                    send(tracker.snapshot())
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
            emit(Input.ConnectionChanged(isConnected = false, reason = cause.diagnosticSummary()))
            fieldRecorder.record(
                FieldRecordingEvent.VehicleFeed(
                    ts = wallClockMillis(),
                    event = "reconnecting",
                    detail = "delay=${RECONNECT_DELAY_MILLIS}ms:${cause.diagnosticSummary()}",
                ),
                flushImmediately = true,
            )
            delay(RECONNECT_DELAY_MILLIS)
            true
        } else {
            false
        }
    }

    private fun recordTripLookup(key: NetworkTripKey, result: TripLookup) {
        val event = when (result) {
            TripLookup.Pending -> return
            is TripLookup.Found -> FieldRecordingEvent.TripLookup(
                ts = wallClockMillis(),
                routeId = key.routeId,
                dir = key.directionId,
                startTime = key.departureSeconds.toString(),
                serviceDate = key.serviceDate,
                outcome = if (result.isReused) "reused" else "found",
                tripId = result.trip.id,
                stops = result.trip.toRecordedStops(),
            )
            is TripLookup.Unavailable -> FieldRecordingEvent.TripLookup(
                ts = wallClockMillis(),
                routeId = key.routeId,
                dir = key.directionId,
                startTime = key.departureSeconds.toString(),
                serviceDate = key.serviceDate,
                outcome = "unavailable",
                error = result.cause,
            )
            is TripLookup.RateLimited -> FieldRecordingEvent.TripLookup(
                ts = wallClockMillis(),
                routeId = key.routeId,
                dir = key.directionId,
                startTime = key.departureSeconds.toString(),
                serviceDate = key.serviceDate,
                outcome = "rate_limited",
                error = "retryAt=${result.retryAtMillis}",
            )
            is TripLookup.Failed -> FieldRecordingEvent.TripLookup(
                ts = wallClockMillis(),
                routeId = key.routeId,
                dir = key.directionId,
                startTime = key.departureSeconds.toString(),
                serviceDate = key.serviceDate,
                outcome = "failed",
                error = listOfNotNull(result.cause, "retryAt=${result.retryAtMillis}").joinToString(";"),
            )
        }
        fieldRecorder.record(event, flushImmediately = result is TripLookup.Found)
    }

    private suspend fun lookUpTrip(key: NetworkTripKey): TripLookup {
        val serviceDate = parseServiceDateOrNull(key.serviceDate)
        val blockedUntil = rateLimitedUntil.get()
        return when {
            serviceDate == null -> TripLookup.Unavailable("invalid_service_date")
            clockMillis() < blockedUntil -> TripLookup.RateLimited(blockedUntil)
            else -> executeTripLookup(key, serviceDate)
        }
    }

    private fun parseServiceDateOrNull(serviceDate: String): LocalDate? = try {
        LocalDate.parse(serviceDate)
    } catch (_: DateTimeException) {
        null
    }

    private suspend fun executeTripLookup(
        key: NetworkTripKey,
        serviceDate: LocalDate,
    ): TripLookup = try {
        tripSource.findTrip(key)?.toDomain(serviceDate)
            ?.also { foundTrips[key] = it }
            ?.let { TripLookup.Found(it) }
            ?: TripLookup.Unavailable("not_found")
    } catch (failure: NetworkFailure) {
        mapTripLookupFailure(failure)
    } catch (error: IllegalArgumentException) {
        TripLookup.Unavailable("invalid_response:${sanitizeDiagnosticDetail(error.message).orEmpty()}")
    }

    private fun mapTripLookupFailure(failure: NetworkFailure): TripLookup {
        val now = clockMillis()
        val cause = failure.diagnosticSummary()
        return when {
            failure is NetworkFailure.Http && failure.statusCode == HTTP_TOO_MANY_REQUESTS -> {
                val retryAtMillis = now + rateLimitCooldownMillis(failure.retryAfterSeconds)
                rateLimitedUntil.accumulateAndGet(retryAtMillis, ::maxOf)
                TripLookup.RateLimited(retryAtMillis)
            }
            failure.isTemporary() -> TripLookup.Failed(retryAtMillis = now + TRIP_RETRY_DELAY_MILLIS, cause = cause)
            else -> TripLookup.Unavailable(cause)
        }
    }

    private fun rateLimitCooldownMillis(retryAfterSeconds: Long?): Long {
        val requestedMillis = retryAfterSeconds
            ?.takeIf { it > 0L }
            ?.coerceAtMost(MAX_RATE_LIMIT_COOLDOWN_MILLIS / MILLIS_PER_SECOND)
            ?.times(MILLIS_PER_SECOND)
        return maxOf(requestedMillis ?: TRIP_RETRY_DELAY_MILLIS, TRIP_RETRY_DELAY_MILLIS)
    }

    private sealed interface Input {
        data object Tick : Input

        data class FilterChanged(val filter: NetworkVehicleFilter) : Input

        data class ConnectionChanged(val isConnected: Boolean, val reason: String? = null) : Input

        data class PositionReceived(val event: NetworkVehicleFeedEvent.PositionReceived) : Input

        data class TripLookedUp(val key: NetworkTripKey, val result: TripLookup) : Input
    }
}

private fun LiveVehicleId.toFilter() =
    NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = operatorId, vehicleNumber = vehicleNumber))

private fun NetworkFailure.isTemporary(): Boolean =
    this is NetworkFailure.Transport ||
        (this is NetworkFailure.Http && (statusCode == HTTP_TOO_MANY_REQUESTS || statusCode >= 500))

private fun NetworkVehicleTrip.toDomain(serviceDate: LocalDate) = VehicleTrip(
    id = id,
    serviceDate = serviceDate,
    stops = stops.map { VehicleTripStop(it.location.toDomain(), it.parentStation?.toDomain()) },
)

private fun NetworkVehicleFilter.describeForLog(): String = when (this) {
    is NetworkVehicleFilter.Around -> "around(r=${radiusMeters}m)"
    is NetworkVehicleFilter.Vehicle -> "vehicle(${id.operatorId}/${id.vehicleNumber})"
    is NetworkVehicleFilter.AnyOf -> "anyOf(count=${filters.size})"
}

private fun com.proj.hslnav.core.network.vehicles.NetworkVehiclePosition.toRecordingEvent(
    ts: Long,
) = FieldRecordingEvent.VehiclePosition(
    ts = ts,
    op = vehicleId.operatorId,
    veh = vehicleId.vehicleNumber,
    mode = mode.name,
    routeId = tripKey.routeId,
    routeName = routeName,
    dir = tripKey.directionId,
    lat = latitude,
    lon = longitude,
    src = source.name,
    posAtMs = recordedAtEpochMillis,
    curStopId = currentStopId,
    nextStopId = nextStopId,
    serviceDate = tripKey.serviceDate,
    startTime = tripKey.departureSeconds.toString(),
)
