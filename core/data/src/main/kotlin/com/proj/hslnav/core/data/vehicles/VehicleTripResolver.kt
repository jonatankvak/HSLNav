package com.proj.hslnav.core.data.vehicles

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.diagnosticKind
import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.vehicles.NetworkTripKey
import com.proj.hslnav.core.network.vehicles.NetworkVehicleTrip
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import java.time.DateTimeException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal const val MAX_PARALLEL_TRIP_LOOKUPS = 4
internal const val MAX_FOUND_TRIPS = 200
internal const val TRIP_RETRY_DELAY_MILLIS = 30_000L
internal const val TRIP_CACHE_GRACE_MILLIS = VEHICLE_STALE_AFTER_MILLIS
internal const val MAX_RATE_LIMIT_COOLDOWN_MILLIS = 300_000L
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val MILLIS_PER_SECOND = 1_000L

internal sealed interface TripLookup {
    data object Pending : TripLookup

    sealed interface Result : TripLookup

    data class Found(val trip: VehicleTrip) : Result

    /** Asking again would give the same answer. */
    data class Unavailable(val cause: String) : Result

    data class Failed(val retryAtMillis: Long, val cause: String) : Result

    /** The shared cooldown decides when to ask again. */
    data object RateLimited : Result
}

internal class FinishedTripLookup(val key: NetworkTripKey, val result: TripLookup.Result)

private class LookupEntry(val lookup: TripLookup, var lastUsedAtMillis: Long)

/**
 * Finds the **Vehicle Trips** of **Live Vehicles**. Everything here is shared by all collectors, so
 * switching from nearby vehicles to one vehicle keeps the found trips and the request limits. What a
 * single collector is waiting for or could not find is in its own [CollectorLookups].
 */
internal class VehicleTripResolver(
    private val tripSource: VehicleTripRemoteSource,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
) {
    private val lookupLimit = Semaphore(MAX_PARALLEL_TRIP_LOOKUPS)
    private val rateLimitedUntilMillis = AtomicLong(0L)

    /** Another collector may already be asking for the same trip. If it finds the trip, one request is enough. */
    private val requests = OneAtATime<NetworkTripKey>()

    /**
     * Kept because vehicles often leave the area and come back later. Drops the trip that no
     * collector used for the longest time. Reading changes the order, so reads need the lock too.
     */
    private val foundTrips = object : LinkedHashMap<NetworkTripKey, VehicleTrip>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<NetworkTripKey, VehicleTrip>): Boolean = size > MAX_FOUND_TRIPS
    }

    /** Lookups for one new collector. They are cancelled with its [scope]. */
    fun lookupsFor(scope: CoroutineScope) = CollectorLookups(scope)

    /** Not thread-safe: one collector calls this for one event at a time. */
    inner class CollectorLookups(private val scope: CoroutineScope) {
        private val lookups = mutableMapOf<NetworkTripKey, LookupEntry>()
        private val finishedLookups = Channel<FinishedTripLookup>(Channel.UNLIMITED)

        /** Pass each of these to [onFinished]. */
        val finished: Flow<FinishedTripLookup> = finishedLookups.receiveAsFlow()

        fun foundTrip(key: NetworkTripKey): VehicleTrip? = (lookups[key]?.lookup as? TripLookup.Found)?.trip

        /**
         * Fills in the trips that any collector already found, forgets unused results once their
         * grace window passes, and starts lookups for the others as far as the limits allow.
         *
         * @param inUse trips that vehicles run now. They stay in the shared found trips.
         */
        fun update(inUse: Set<NetworkTripKey>) {
            val now = clock.elapsedMillis()
            inUse.forEach { key -> lookups[key]?.lastUsedAtMillis = now }
            lookups.entries.removeAll { (key, entry) ->
                key !in inUse &&
                    entry.lookup !is TripLookup.Pending &&
                    now - entry.lastUsedAtMillis >= TRIP_CACHE_GRACE_MILLIS
            }
            inUse.forEach { useKnownTrip(it, now) }
            startLookups(inUse, now)
        }

        fun onFinished(finished: FinishedTripLookup) {
            val now = clock.elapsedMillis()
            when (val result = finished.result) {
                TripLookup.RateLimited -> lookups.remove(finished.key)
                else -> lookups[finished.key] = LookupEntry(result, now)
            }
            logProblem(finished.result)
        }

        private fun useKnownTrip(key: NetworkTripKey, nowMillis: Long) {
            // Asked for every trip in use, because that also marks it as recently used.
            val trip = knownTrip(key) ?: return
            when (lookups[key]?.lookup) {
                // A pending lookup brings its own result.
                TripLookup.Pending, is TripLookup.Found -> Unit
                else -> lookups[key] = LookupEntry(TripLookup.Found(trip), nowMillis)
            }
        }

        private fun startLookups(inUse: Set<NetworkTripKey>, nowMillis: Long) {
            val freeSlots = MAX_PARALLEL_TRIP_LOOKUPS - lookups.values.count { it.lookup is TripLookup.Pending }
            if (freeSlots <= 0 || nowMillis < rateLimitedUntilMillis.get()) return
            inUse.filter { needsLookup(it, nowMillis) }.take(freeSlots).forEach { key ->
                lookups[key] = LookupEntry(TripLookup.Pending, nowMillis)
                scope.launch { finishedLookups.send(FinishedTripLookup(key, findTrip(key))) }
            }
        }

        private fun needsLookup(key: NetworkTripKey, nowMillis: Long): Boolean =
            when (val lookup = lookups[key]?.lookup) {
                null -> true
                is TripLookup.Failed -> nowMillis >= lookup.retryAtMillis
                else -> false
            }
    }

    private fun knownTrip(key: NetworkTripKey): VehicleTrip? = synchronized(foundTrips) { foundTrips[key] }

    private suspend fun findTrip(key: NetworkTripKey): TripLookup.Result = requests.run(key) {
        knownTrip(key)?.let(TripLookup::Found) ?: lookupLimit.withPermit { requestTrip(key) }
    }

    private suspend fun requestTrip(key: NetworkTripKey): TripLookup.Result {
        val serviceDate = parseServiceDateOrNull(key.serviceDate)
        return when {
            serviceDate == null -> TripLookup.Unavailable("invalid_service_date")
            // The limit may have been hit while this lookup waited for its turn.
            clock.elapsedMillis() < rateLimitedUntilMillis.get() -> TripLookup.RateLimited
            else -> requestTrip(key, serviceDate)
        }
    }

    private suspend fun requestTrip(key: NetworkTripKey, serviceDate: LocalDate): TripLookup.Result = try {
        tripSource.findTrip(key)?.toDomain(serviceDate)
            ?.also { synchronized(foundTrips) { foundTrips[key] = it } }
            ?.let(TripLookup::Found)
            ?: TripLookup.Unavailable("not_found")
    } catch (failure: NetworkFailure) {
        onRequestFailed(failure)
    } catch (_: IllegalArgumentException) {
        TripLookup.Unavailable("invalid_response")
    }

    private fun onRequestFailed(failure: NetworkFailure): TripLookup.Result {
        val now = clock.elapsedMillis()
        val cause = failure.diagnosticKind()
        return when {
            failure is NetworkFailure.Http && failure.statusCode == HTTP_TOO_MANY_REQUESTS -> {
                val retryAtMillis = now + rateLimitCooldownMillis(failure.retryAfterSeconds)
                rateLimitedUntilMillis.accumulateAndGet(retryAtMillis, ::maxOf)
                TripLookup.RateLimited
            }
            failure.isTemporary() -> TripLookup.Failed(retryAtMillis = now + TRIP_RETRY_DELAY_MILLIS, cause = cause)
            else -> TripLookup.Unavailable(cause)
        }
    }

    private fun logProblem(result: TripLookup.Result) {
        val problem = when (result) {
            is TripLookup.Found -> return
            is TripLookup.Unavailable -> DiagnosticEvent.TripLookupFailed("unavailable", result.cause)
            TripLookup.RateLimited -> DiagnosticEvent.TripLookupFailed("rate_limited", cause = null)
            is TripLookup.Failed -> DiagnosticEvent.TripLookupFailed("failed", result.cause)
        }
        diagnostics.log(problem)
    }
}

private fun parseServiceDateOrNull(serviceDate: String): LocalDate? = try {
    LocalDate.parse(serviceDate)
} catch (_: DateTimeException) {
    null
}

private fun rateLimitCooldownMillis(retryAfterSeconds: Long?): Long {
    val requestedMillis = retryAfterSeconds
        ?.takeIf { it > 0L }
        ?.coerceAtMost(MAX_RATE_LIMIT_COOLDOWN_MILLIS / MILLIS_PER_SECOND)
        ?.times(MILLIS_PER_SECOND)
    return maxOf(requestedMillis ?: TRIP_RETRY_DELAY_MILLIS, TRIP_RETRY_DELAY_MILLIS)
}

private fun NetworkFailure.isTemporary(): Boolean =
    this is NetworkFailure.Transport || (this is NetworkFailure.Http && statusCode >= 500)

private fun NetworkVehicleTrip.toDomain(serviceDate: LocalDate) = VehicleTrip(
    id = id,
    serviceDate = serviceDate,
    stops = stops.map { VehicleTripStop(it.location.toDomain(), it.parentStation?.toDomain()) },
)
