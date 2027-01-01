package com.helstop.core.data.nearby

import android.database.SQLException
import com.helstop.core.common.coroutines.DefaultDispatcher
import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.common.diagnostics.Diagnostics
import com.helstop.core.data.DeviceClock
import com.helstop.core.data.diagnosticKind
import com.helstop.core.database.cache.CachedNearbyTransitBucket
import com.helstop.core.database.cache.NearbyTransitApiCache
import com.helstop.core.database.cache.NearbyTransitCacheKey
import com.helstop.core.model.NearbyTransitData
import com.helstop.core.network.NetworkFailure
import com.helstop.core.network.nearby.NearbyTransitRemoteSource
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal const val NEARBY_FRESH_TTL_MILLIS: Long = 15L * 60L * 1_000L
internal const val NEARBY_STALE_TTL_MILLIS: Long = 24L * 60L * 60L * 1_000L
internal const val NEARBY_MAX_CACHED_BUCKETS: Int = 25

@Singleton
class DefaultNearbyTransitRepository @Inject internal constructor(
    private val remoteSource: NearbyTransitRemoteSource,
    private val apiCache: NearbyTransitApiCache,
    private val bundledAssetSource: BundledNearbyTransitAssetSource,
    private val clock: DeviceClock,
    private val diagnostics: Diagnostics,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : NearbyTransitRepository {
    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        val invalidQuery = validateQuery(latitude, longitude, radiusMeters)
        if (invalidQuery != null) return Result.failure(invalidQuery)

        // Mapping rows and responses, Station Grouping, and measuring bundled stops all keep the processor busy.
        return withContext(dispatcher) { load(latitude, longitude, radiusMeters, forceRefresh) }
    }

    private suspend fun load(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        val bucket = snapToNearbyTransitBucket(latitude = latitude, longitude = longitude)
        val cacheKey = bucket.cacheKey(radiusMeters)
        val now = clock.nowMillis()
        val cachedBucket = readCache(
            cacheKey = cacheKey,
            minFetchedAtEpochMillis = now - NEARBY_STALE_TTL_MILLIS,
            accessedAtEpochMillis = now,
        )

        return if (!forceRefresh && cachedBucket != null && cachedBucket.isFreshAt(now)) {
            Result.success(cachedBucket.toData())
        } else {
            fetchFromRemoteOrFallback(
                bucket = bucket,
                cacheKey = cacheKey,
                radiusMeters = radiusMeters,
                cachedBucket = cachedBucket,
            )
        }
    }

    private suspend fun fetchFromRemoteOrFallback(
        bucket: NearbyTransitSpatialBucket,
        cacheKey: NearbyTransitCacheKey,
        radiusMeters: Int,
        cachedBucket: CachedNearbyTransitBucket?,
    ): Result<NearbyTransitData> = try {
        val response = remoteSource.getNearbyTransit(
            latitude = bucket.snappedLatitude,
            longitude = bucket.snappedLongitude,
            radiusMeters = radiusMeters,
        )
        val items = response.entries.toNearbyTransitItems()
        if (response.cacheable) {
            val writeTime = clock.nowMillis()
            writeCache(
                bucket = CachedNearbyTransitBucket(cacheKey, fetchedAtEpochMillis = writeTime, items),
                minFetchedAtEpochMillis = writeTime - NEARBY_STALE_TTL_MILLIS,
            )
        }
        Result.success(NearbyTransitData(items))
    } catch (error: CancellationException) {
        throw error
    } catch (error: NetworkFailure.Configuration) {
        val bundled = bundledAssetSource.getNearbyTransit(
            latitude = bucket.snappedLatitude,
            longitude = bucket.snappedLongitude,
            radiusMeters = radiusMeters,
        )
        logProblem("fallback_bundled", error.diagnosticKind())
        Result.success(bundled)
    } catch (error: NetworkFailure) {
        resolveNetworkFailure(
            error = error,
            bucket = bucket,
            radiusMeters = radiusMeters,
            cachedBucket = cachedBucket,
        )
    } catch (error: IllegalArgumentException) {
        logProblem("failed", cause = "invalid_response")
        Result.failure(NearbyTransitFailure.InvalidResponse(error))
    }

    private suspend fun resolveNetworkFailure(
        error: NetworkFailure,
        bucket: NearbyTransitSpatialBucket,
        radiusMeters: Int,
        cachedBucket: CachedNearbyTransitBucket?,
    ): Result<NearbyTransitData> {
        val isTransientFailure = error is NetworkFailure.Transport ||
            (error is NetworkFailure.Http && error.statusCode >= 500)
        val allowsStaleCache = error is NetworkFailure.Http &&
            (error.statusCode == 401 || error.statusCode == 403 || error.statusCode == 429)
        val cause = error.diagnosticKind()

        return when {
            isTransientFailure && cachedBucket != null -> {
                logProblem("fallback_stale_cache", cause)
                Result.success(cachedBucket.toData().copy(isOfflineFallback = true))
            }
            isTransientFailure -> {
                val bundled = bundledAssetSource.getNearbyTransit(
                    latitude = bucket.snappedLatitude,
                    longitude = bucket.snappedLongitude,
                    radiusMeters = radiusMeters,
                )
                if (bundled.items.isNotEmpty()) {
                    logProblem("fallback_bundled", cause)
                    Result.success(bundled)
                } else {
                    logProblem("failed", cause)
                    Result.failure(error.toDataFailure())
                }
            }
            allowsStaleCache && cachedBucket != null -> {
                logProblem("fallback_stale_cache", cause)
                Result.success(cachedBucket.toData().copy(isOfflineFallback = true))
            }
            else -> {
                logProblem("failed", cause)
                Result.failure(error.toDataFailure())
            }
        }
    }

    private fun logProblem(outcome: String, cause: String) =
        diagnostics.log(DiagnosticEvent.TransitDataProblem("nearby_transit", outcome, cause))

    // The API cache is disposable (ADR-0003): storage failures must not fail a nearby transit read.
    private suspend fun readCache(
        cacheKey: NearbyTransitCacheKey,
        minFetchedAtEpochMillis: Long,
        accessedAtEpochMillis: Long,
    ): CachedNearbyTransitBucket? = try {
        apiCache.getBucket(
            key = cacheKey,
            minFetchedAtEpochMillis = minFetchedAtEpochMillis,
            accessedAtEpochMillis = accessedAtEpochMillis,
        )
    } catch (error: SQLException) {
        logger.log(Level.WARNING, "Reading nearby transit cache bucket failed", error)
        null
    }

    private suspend fun writeCache(
        bucket: CachedNearbyTransitBucket,
        minFetchedAtEpochMillis: Long,
    ) {
        try {
            apiCache.putBucket(
                bucket = bucket,
                minFetchedAtEpochMillis = minFetchedAtEpochMillis,
                maxBuckets = NEARBY_MAX_CACHED_BUCKETS,
            )
        } catch (error: SQLException) {
            logger.log(Level.WARNING, "Writing nearby transit cache bucket failed", error)
        }
    }

    private companion object {
        val logger: Logger = Logger.getLogger("NearbyTransitRepository")
    }
}

private fun CachedNearbyTransitBucket.isFreshAt(nowEpochMillis: Long): Boolean {
    val ageMillis = nowEpochMillis - fetchedAtEpochMillis
    return ageMillis in 0 until NEARBY_FRESH_TTL_MILLIS
}

private fun CachedNearbyTransitBucket.toData() = NearbyTransitData(items)

private fun validateQuery(latitude: Double, longitude: Double, radiusMeters: Int): NearbyTransitFailure.InvalidQuery? =
    when {
        !latitude.isFinite() || latitude !in -90.0..90.0 -> NearbyTransitFailure.InvalidQuery(
            "Latitude must be finite and between -90 and 90.",
        )
        !longitude.isFinite() || longitude !in -180.0..180.0 -> NearbyTransitFailure.InvalidQuery(
            "Longitude must be finite and between -180 and 180.",
        )
        radiusMeters !in 1..5_000 -> NearbyTransitFailure.InvalidQuery(
            "Radius must be between 1 and 5000 metres.",
        )
        else -> null
    }

private fun NetworkFailure.toDataFailure(): NearbyTransitFailure = when (this) {
    is NetworkFailure.Configuration -> NearbyTransitFailure.Configuration(this)
    is NetworkFailure.Transport -> NearbyTransitFailure.Connection(this)
    is NetworkFailure.Http -> when (statusCode) {
        401, 403 -> NearbyTransitFailure.Authorization(statusCode, this)
        429 -> NearbyTransitFailure.RateLimited(retryAfterSeconds, this)
        in 400..499 -> NearbyTransitFailure.RequestRejected(statusCode, this)
        else -> NearbyTransitFailure.ServiceUnavailable(statusCode, this)
    }
    is NetworkFailure.GraphQl,
    is NetworkFailure.InvalidPayload,
    -> NearbyTransitFailure.InvalidResponse(this)
}
