package com.proj.hslnav.core.data.nearby

import android.database.SQLException
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecordingEvent
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.data.recording.diagnosticSummary
import com.proj.hslnav.core.data.recording.sanitizeDiagnosticDetail
import com.proj.hslnav.core.data.toDomain
import com.proj.hslnav.core.data.toTransitLocationKind
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.database.cache.CachedNearbyTransitBucket
import com.proj.hslnav.core.database.cache.CachedNearbyTransitItem
import com.proj.hslnav.core.database.cache.CachedNearbyTransitStation
import com.proj.hslnav.core.database.cache.NearbyTransitApiCache
import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.nearby.NearbyTransitRemoteSource
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

internal const val NEARBY_FRESH_TTL_MILLIS: Long = 15L * 60L * 1_000L
internal const val NEARBY_STALE_TTL_MILLIS: Long = 24L * 60L * 60L * 1_000L
internal const val NEARBY_MAX_CACHED_BUCKETS: Int = 25

@Singleton
class DefaultNearbyTransitRepository internal constructor(
    private val remoteSource: NearbyTransitRemoteSource,
    private val apiCache: NearbyTransitApiCache,
    private val bundledAssetSource: BundledNearbyTransitAssetSource,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val fieldRecorder: FieldRecorder = NoOpFieldRecorder,
) : NearbyTransitRepository {
    @Inject
    constructor(
        remoteSource: NearbyTransitRemoteSource,
        apiCache: NearbyTransitApiCache,
        bundledAssetSource: BundledNearbyTransitAssetSource,
        fieldRecorder: FieldRecorder,
    ) : this(
        remoteSource = remoteSource,
        apiCache = apiCache,
        bundledAssetSource = bundledAssetSource,
        clockMillis = System::currentTimeMillis,
        fieldRecorder = fieldRecorder,
    )

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        val invalidQuery = validateQuery(latitude, longitude, radiusMeters)
        if (invalidQuery != null) return Result.failure(invalidQuery)

        val bucket = snapToNearbyTransitBucket(latitude = latitude, longitude = longitude)
        val cacheKey = bucket.cacheKey(radiusMeters)
        val now = clockMillis()
        val cachedBucket = readCache(
            cacheKey = cacheKey,
            minFetchedAtEpochMillis = now - NEARBY_STALE_TTL_MILLIS,
            accessedAtEpochMillis = now,
        )

        return if (!forceRefresh && cachedBucket != null && cachedBucket.isFreshAt(now)) {
            val domain = cachedBucket.toDomain()
            recordRequest("cache_fresh", radiusMeters, domain.items.size, cause = null)
            Result.success(domain)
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
        val domainData = NearbyTransitData(
            items = response.items.map { item ->
                NearbyTransitItem(
                    location = item.location.toDomain(),
                    walkingDistanceMeters = item.walkingDistanceMeters,
                    parentStation = item.parentStation?.toDomain(),
                )
            },
        )
        if (response.cacheable) {
            val writeTime = clockMillis()
            writeCache(
                bucket = domainData.toCachedBucket(key = cacheKey, timestampEpochMillis = writeTime),
                minFetchedAtEpochMillis = writeTime - NEARBY_STALE_TTL_MILLIS,
            )
        }
        recordRequest("remote_ok", radiusMeters, domainData.items.size, cause = null)
        Result.success(domainData)
    } catch (error: CancellationException) {
        throw error
    } catch (error: NetworkFailure.Configuration) {
        val bundled = bundledAssetSource.getNearbyTransit(
            latitude = bucket.snappedLatitude,
            longitude = bucket.snappedLongitude,
            radiusMeters = radiusMeters,
        )
        recordRequest("fallback_bundled", radiusMeters, bundled.items.size, cause = error.diagnosticSummary())
        Result.success(bundled)
    } catch (error: NetworkFailure) {
        resolveNetworkFailure(
            error = error,
            bucket = bucket,
            radiusMeters = radiusMeters,
            cachedBucket = cachedBucket,
        )
    } catch (error: IllegalArgumentException) {
        recordRequest(
            "failed",
            radiusMeters,
            itemCount = null,
            cause = "invalid_response:${sanitizeDiagnosticDetail(error.message).orEmpty()}",
        )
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
        val cause = error.diagnosticSummary()

        return when {
            isTransientFailure && cachedBucket != null -> {
                val cached = cachedBucket.toDomain()
                recordRequest("fallback_stale_cache", radiusMeters, cached.items.size, cause)
                Result.success(cached)
            }
            isTransientFailure -> {
                val bundled = bundledAssetSource.getNearbyTransit(
                    latitude = bucket.snappedLatitude,
                    longitude = bucket.snappedLongitude,
                    radiusMeters = radiusMeters,
                )
                if (bundled.items.isNotEmpty()) {
                    recordRequest("fallback_bundled", radiusMeters, bundled.items.size, cause)
                    Result.success(bundled)
                } else {
                    recordRequest("failed", radiusMeters, itemCount = 0, cause = cause)
                    Result.failure(NearbyTransitFailure.Connection(error))
                }
            }
            allowsStaleCache && cachedBucket != null -> {
                val cached = cachedBucket.toDomain()
                recordRequest("fallback_stale_cache", radiusMeters, cached.items.size, cause)
                Result.success(cached)
            }
            else -> {
                recordRequest("failed", radiusMeters, itemCount = null, cause = cause)
                Result.failure(error.toDataFailure())
            }
        }
    }

    private fun recordRequest(outcome: String, radiusMeters: Int, itemCount: Int?, cause: String?) {
        fieldRecorder.record(
            FieldRecordingEvent.RequestResult(
                ts = clockMillis(),
                api = "nearby_transit",
                outcome = outcome,
                target = "r=${radiusMeters}m",
                itemCount = itemCount,
                cause = cause,
            ),
            flushImmediately = cause != null,
        )
    }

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

private fun NearbyTransitData.toCachedBucket(
    key: NearbyTransitCacheKey,
    timestampEpochMillis: Long,
): CachedNearbyTransitBucket = CachedNearbyTransitBucket(
    key = key,
    fetchedAtEpochMillis = timestampEpochMillis,
    lastAccessedAtEpochMillis = timestampEpochMillis,
    items = items.map(NearbyTransitItem::toCachedItem),
)

private fun NearbyTransitItem.toCachedItem(): CachedNearbyTransitItem = CachedNearbyTransitItem(
    locationId = location.id,
    name = location.name,
    latitude = location.position.latitude,
    longitude = location.position.longitude,
    kind = location.kind.name,
    modes = location.modes.mapTo(linkedSetOf(), TransitMode::name),
    walkingDistanceMeters = walkingDistanceMeters,
    parentStation = parentStation?.let { parent ->
        CachedNearbyTransitStation(
            locationId = parent.id,
            name = parent.name,
            latitude = parent.position.latitude,
            longitude = parent.position.longitude,
            modes = parent.modes.mapTo(linkedSetOf(), TransitMode::name),
        )
    },
)

private fun CachedNearbyTransitBucket.toDomain(): NearbyTransitData = NearbyTransitData(
    items = items.map(CachedNearbyTransitItem::toDomain),
    isOfflineFallback = false,
)

private fun CachedNearbyTransitItem.toDomain(): NearbyTransitItem = NearbyTransitItem(
    location = TransitLocation(
        id = locationId,
        name = name,
        position = GeoPoint(latitude = latitude, longitude = longitude),
        kind = kind.toTransitLocationKind(),
        modes = modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull)
            .ifEmpty { linkedSetOf(TransitMode.OTHER) },
    ),
    walkingDistanceMeters = walkingDistanceMeters,
    parentStation = parentStation?.let { parent ->
        TransitLocation(
            id = parent.locationId,
            name = parent.name,
            position = GeoPoint(latitude = parent.latitude, longitude = parent.longitude),
            kind = TransitLocationKind.STATION,
            modes = parent.modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull),
        )
    },
)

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
        else -> NearbyTransitFailure.Connection(this)
    }
    is NetworkFailure.GraphQl,
    is NetworkFailure.InvalidPayload,
    -> NearbyTransitFailure.InvalidResponse(this)
}
