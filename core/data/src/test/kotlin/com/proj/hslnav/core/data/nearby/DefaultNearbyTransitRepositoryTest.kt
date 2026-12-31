package com.proj.hslnav.core.data.nearby

import android.database.SQLException
import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.database.cache.CachedNearbyTransitBucket
import com.proj.hslnav.core.database.cache.NearbyTransitApiCache
import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.nearby.NearbyTransitRemoteSource
import com.proj.hslnav.core.network.nearby.NetworkNearbyTransitData
import com.proj.hslnav.core.network.nearby.NetworkNearbyTransitItem
import com.proj.hslnav.core.testing.fakes.FakeClock
import com.proj.hslnav.core.testing.fakes.FakeDiagnostics
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNearbyTransitRepositoryTest {
    private val bundledAssetSource = BundledNearbyTransitAssetSource(Dispatchers.Unconfined)

    @Test
    fun mapsNetworkModelsToDomainModelsAndSendsSnappedCoordinates() = runTest {
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(
                items = listOf(
                    NetworkNearbyTransitItem(
                        location = NetworkTransitLocation(
                            id = "HSL:1000001",
                            name = "Central",
                            latitude = 60.17,
                            longitude = 24.94,
                            kind = NetworkTransitLocationKind.STATION,
                            modes = setOf(NetworkTransitMode.COMMUTER_RAIL, NetworkTransitMode.METRO),
                        ),
                        walkingDistanceMeters = 140,
                    ),
                ),
            )
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 100_000L },
        )

        val item = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow().items.single()

        assertEquals("HSL:1000001", item.location.id)
        assertEquals(TransitLocationKind.STATION, item.location.kind)
        assertEquals(setOf(TransitMode.COMMUTER_RAIL, TransitMode.METRO), item.location.modes)
        assertEquals(140, item.walkingDistanceMeters)
        assertEquals(60.1700, remoteSource.queries.single().latitude, 0.000001)
        assertEquals(24.9380, remoteSource.queries.single().longitude, 0.000001)
    }

    @Test
    fun jitteredCoordinatesWithinSameBucketHitFreshCache() = runTest {
        var now = 100_000L
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            sampleNetworkResponse("HSL:cached-1")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val first = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        now += 60_000L
        val second = repository.getNearbyTransit(60.17005, 24.9382, 800).getOrThrow()

        assertEquals(1, remoteSource.queries.size)
        assertEquals("HSL:cached-1", first.items.single().location.id)
        assertEquals("HSL:cached-1", second.items.single().location.id)
        assertFalse(second.isOfflineFallback)
    }

    @Test
    fun freshCacheExpiresAfterFifteenMinutesAndFetchesRemote() = runTest {
        var now = 1_000_000L
        var callCount = 0
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            callCount++
            sampleNetworkResponse("HSL:call-$callCount")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        val initial = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()
        now += NEARBY_FRESH_TTL_MILLIS - 1L
        val stillFresh = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()
        now += 1L
        val refreshed = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()

        assertEquals("HSL:call-1", initial.items.single().location.id)
        assertEquals("HSL:call-1", stillFresh.items.single().location.id)
        assertEquals("HSL:call-2", refreshed.items.single().location.id)
        assertEquals(2, callCount)
    }

    @Test
    fun forceRefreshBypassesFreshCacheAndUpdatesStoredBucket() = runTest {
        var callCount = 0
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            callCount++
            sampleNetworkResponse("HSL:v$callCount")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        assertEquals("HSL:v1", repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow().items.single().location.id)
        assertEquals(
            "HSL:v2",
            repository.getNearbyTransit(60.17, 24.94, 800, forceRefresh = true).getOrThrow().items.single().location.id,
        )
        assertEquals("HSL:v2", repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow().items.single().location.id)
        assertEquals(2, callCount)
    }

    @Test
    fun emptyRemoteResponseIsCachedAndServedOnFreshHit() = runTest {
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(items = emptyList(), cacheable = true)
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        assertTrue(repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow().items.isEmpty())
        assertTrue(repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow().items.isEmpty())
        assertEquals(1, remoteSource.queries.size)
    }

    @Test
    fun nonCacheableResponseIsReturnedWithoutCaching() = runTest {
        var callCount = 0
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            callCount++
            sampleNetworkResponse("HSL:call-$callCount", cacheable = callCount > 1)
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val first = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()
        val second = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()

        assertEquals("HSL:call-1", first.items.single().location.id)
        assertEquals("HSL:call-2", second.items.single().location.id)
        assertEquals(2, callCount)
    }

    @Test
    fun fallsBackToOfflineHelsinkiDatasetWhenApiKeyIsBlank() = runTest {
        val repository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.Configuration()),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val data = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()

        assertTrue(data.isOfflineFallback)
        assertTrue(data.items.isNotEmpty())
        assertTrue(data.items.any { it.location.name == "Rautatientorin metroasema" })
    }

    @Test
    fun transportAndServerFailuresServeStaleCacheWithin24Hours() = runTest {
        var now = 1_000_000L
        var failure: Throwable? = null
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            failure?.let { throw it }
            sampleNetworkResponse("HSL:stale-ok")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()

        // Advance beyond 15m fresh TTL but within 24h stale window
        now += NEARBY_FRESH_TTL_MILLIS + 60_000L
        failure = NetworkFailure.Transport(IllegalStateException())
        val fromTransport = repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()
        assertEquals("HSL:stale-ok", fromTransport.items.single().location.id)
        assertFalse(fromTransport.isOfflineFallback)

        failure = NetworkFailure.Http(statusCode = 503, retryAfterSeconds = null, cause = IllegalStateException())
        val fromServerError = repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()
        assertEquals("HSL:stale-ok", fromServerError.items.single().location.id)
    }

    @Test
    fun whatThePlayerGetsInsteadOfCurrentStopsIsLoggedWithoutThePlace() = runTest {
        var now = 1_000_000L
        var failure: Throwable? = null
        val diagnostics = FakeDiagnostics()
        val repository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
                failure?.let { throw it }
                sampleNetworkResponse("HSL:cached")
            },
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
            diagnostics = diagnostics,
        )
        repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()
        assertTrue("current stops are no problem", diagnostics.events.isEmpty())

        now += NEARBY_FRESH_TTL_MILLIS + 60_000L
        failure = NetworkFailure.Transport(SocketTimeoutException())
        repository.getNearbyTransit(60.3168, 24.9686, 800)
        repository.getNearbyTransit(60.1699, 24.9384, 800)
        repository.getNearbyTransit(60.4, 25.1, 800)

        assertEquals(
            listOf("fallback_stale_cache", "fallback_bundled", "failed").map {
                DiagnosticEvent.TransitDataProblem("nearby_transit", outcome = it, cause = "transport_timeout")
            },
            diagnostics.events,
        )
    }

    @Test
    fun transportFailureOnCacheMissInCentralHelsinkiFallsBackToBundledStops() = runTest {
        val repository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val data = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()

        assertTrue(data.isOfflineFallback)
        assertTrue(data.items.isNotEmpty())
    }

    @Test
    fun transportFailureOnCacheMissOutsideBundledAreaReturnsConnectionError() = runTest {
        val repository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        // Vantaa Airport — outside the bundled central-Helsinki snapshot
        val result = repository.getNearbyTransit(60.3168, 24.9686, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.Connection)
    }

    @Test
    fun expiredBucketBeyond24HoursIsNotServedOnTransportFailure() = runTest {
        var now = 1_000_000L
        var shouldFail = false
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            if (shouldFail) throw NetworkFailure.Transport(IllegalStateException())
            sampleNetworkResponse("HSL:old")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()

        now += NEARBY_STALE_TTL_MILLIS + 1L
        shouldFail = true
        val result = repository.getNearbyTransit(60.3168, 24.9686, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.Connection)
    }

    @Test
    fun authAndRateLimitErrorsServeStaleCacheWhenPresentAndSurfaceFailureOnMiss() = runTest {
        var now = 1_000_000L
        var failure: Throwable? = null
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            failure?.let { throw it }
            sampleNetworkResponse("HSL:cached")
        }
        val cache = InMemoryNearbyTransitApiCache()
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        // Seed cache for central Helsinki
        repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        now += NEARBY_FRESH_TTL_MILLIS + 1L

        failure = NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 45, cause = IllegalStateException())
        assertEquals(
            "HSL:cached",
            repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow().items.single().location.id,
        )

        failure = NetworkFailure.Http(statusCode = 403, retryAfterSeconds = null, cause = IllegalStateException())
        assertEquals(
            "HSL:cached",
            repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow().items.single().location.id,
        )

        // On a cache miss (even in central Helsinki), 429 and 401/403 must surface instead of bundled fallback
        cache.clear()
        failure = NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 45, cause = IllegalStateException())
        val rateLimited = repository.getNearbyTransit(60.1699, 24.9384, 800).exceptionOrNull()
            as NearbyTransitFailure.RateLimited
        assertEquals(45L, rateLimited.retryAfterSeconds)

        failure = NetworkFailure.Http(statusCode = 401, retryAfterSeconds = null, cause = IllegalStateException())
        val unauthorized = repository.getNearbyTransit(60.1699, 24.9384, 800).exceptionOrNull()
            as NearbyTransitFailure.Authorization
        assertEquals(401, unauthorized.statusCode)
    }

    @Test
    fun clientAndInvalidPayloadErrorsAreNotMaskedByBundledFallback() = runTest {
        val badRequestRepo = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(
                NetworkFailure.Http(statusCode = 400, retryAfterSeconds = null, cause = IllegalStateException()),
            ),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val badRequestResult = badRequestRepo.getNearbyTransit(60.1699, 24.9384, 800)
        assertTrue(badRequestResult.exceptionOrNull() is NearbyTransitFailure.RequestRejected)

        val invalidPayloadRepo = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.InvalidPayload("data")),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val invalidPayloadResult = invalidPayloadRepo.getNearbyTransit(60.1699, 24.9384, 800)
        assertTrue(invalidPayloadResult.exceptionOrNull() is NearbyTransitFailure.InvalidResponse)
    }

    @Test
    fun capsCacheAt25LruBuckets() = runTest {
        var now = 1_000_000L
        val cache = InMemoryNearbyTransitApiCache()
        val remoteSource = RecordingNearbyTransitRemoteSource { lat, _, _ ->
            sampleNetworkResponse("HSL:$lat")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            apiCache = cache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        for (i in 0 until 26) {
            now += 1_000L
            repository.getNearbyTransit(60.10 + i * 0.002, 24.94, 800).getOrThrow()
        }

        assertEquals(NEARBY_MAX_CACHED_BUCKETS, cache.bucketCount())
        // Re-querying the oldest (evicted) bucket must hit remote again
        val callsBefore = remoteSource.queries.size
        now += 1_000L
        repository.getNearbyTransit(60.10, 24.94, 800).getOrThrow()
        assertEquals(callsBefore + 1, remoteSource.queries.size)
    }

    @Test
    fun rejectsInvalidInputBeforeCallingNetwork() = runTest {
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(emptyList())
        }
        val result = createRepository(
            remoteSource = remoteSource,
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = DeviceClock(),
        ).getNearbyTransit(Double.NaN, 24.94, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.InvalidQuery)
        assertTrue(remoteSource.queries.isEmpty())
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotWrappedInResult() = runTest {
        createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(CancellationException()),
            apiCache = InMemoryNearbyTransitApiCache(),
            bundledAssetSource = bundledAssetSource,
            clock = DeviceClock(),
        ).getNearbyTransit(60.17, 24.94, 800)
    }

    @Test
    fun cacheReadSqlExceptionFallsThroughToRemoteAndFallback() = runTest {
        val throwingReadCache = object : NearbyTransitApiCache {
            override suspend fun getBucket(
                key: NearbyTransitCacheKey,
                minFetchedAtEpochMillis: Long,
                accessedAtEpochMillis: Long,
            ): CachedNearbyTransitBucket? = throw SQLException("disk read error")

            override suspend fun putBucket(
                bucket: CachedNearbyTransitBucket,
                minFetchedAtEpochMillis: Long,
                maxBuckets: Int,
            ) = Unit

            override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) = Unit
        }
        val onlineRepository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse("HSL:remote-ok") },
            apiCache = throwingReadCache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val onlineData = onlineRepository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertEquals("HSL:remote-ok", onlineData.items.single().location.id)
        assertFalse(onlineData.isOfflineFallback)

        val offlineRepository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            apiCache = throwingReadCache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val fallbackData = offlineRepository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertTrue(fallbackData.isOfflineFallback)
        assertTrue(fallbackData.items.isNotEmpty())
    }

    @Test
    fun cacheWriteSqlExceptionStillReturnsFetchedRemoteData() = runTest {
        val throwingWriteCache = object : NearbyTransitApiCache {
            override suspend fun getBucket(
                key: NearbyTransitCacheKey,
                minFetchedAtEpochMillis: Long,
                accessedAtEpochMillis: Long,
            ): CachedNearbyTransitBucket? = null

            override suspend fun putBucket(
                bucket: CachedNearbyTransitBucket,
                minFetchedAtEpochMillis: Long,
                maxBuckets: Int,
            ): Unit = throw SQLException("disk full")

            override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) = Unit
        }
        val repository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse("HSL:fresh") },
            apiCache = throwingWriteCache,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val data = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()

        assertEquals("HSL:fresh", data.items.single().location.id)
        assertFalse(data.isOfflineFallback)
    }

    @Test(expected = CancellationException::class)
    fun cancellationDuringCacheReadIsNotSwallowed() = runTest {
        val cancellingCache = object : NearbyTransitApiCache {
            override suspend fun getBucket(
                key: NearbyTransitCacheKey,
                minFetchedAtEpochMillis: Long,
                accessedAtEpochMillis: Long,
            ): CachedNearbyTransitBucket? = throw CancellationException("cancelled")

            override suspend fun putBucket(
                bucket: CachedNearbyTransitBucket,
                minFetchedAtEpochMillis: Long,
                maxBuckets: Int,
            ) = Unit

            override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) = Unit
        }
        createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse("HSL:unused") },
            apiCache = cancellingCache,
            bundledAssetSource = bundledAssetSource,
            clock = DeviceClock(),
        ).getNearbyTransit(60.17, 24.94, 800)
    }

    private fun sampleNetworkResponse(
        id: String,
        cacheable: Boolean = true,
    ): NetworkNearbyTransitData = NetworkNearbyTransitData(
        items = listOf(
            NetworkNearbyTransitItem(
                location = NetworkTransitLocation(
                    id = id,
                    name = id,
                    latitude = 60.17,
                    longitude = 24.94,
                    kind = NetworkTransitLocationKind.STOP,
                    modes = setOf(NetworkTransitMode.BUS),
                ),
                walkingDistanceMeters = 120,
            ),
        ),
        cacheable = cacheable,
    )
}

private fun createRepository(
    remoteSource: NearbyTransitRemoteSource,
    apiCache: NearbyTransitApiCache,
    bundledAssetSource: BundledNearbyTransitAssetSource,
    clock: DeviceClock,
    diagnostics: Diagnostics = FakeDiagnostics(),
) = DefaultNearbyTransitRepository(
    remoteSource,
    apiCache,
    bundledAssetSource,
    clock,
    diagnostics,
)

private data class RecordedNearbyQuery(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
)

private class RecordingNearbyTransitRemoteSource(
    private val handler: suspend (Double, Double, Int) -> NetworkNearbyTransitData,
) : NearbyTransitRemoteSource {
    val queries = mutableListOf<RecordedNearbyQuery>()

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): NetworkNearbyTransitData {
        queries += RecordedNearbyQuery(latitude, longitude, radiusMeters)
        return handler(latitude, longitude, radiusMeters)
    }
}

private class FailingNearbyTransitRemoteSource(
    private val failure: Throwable,
) : NearbyTransitRemoteSource {
    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): NetworkNearbyTransitData = throw failure
}

internal class InMemoryNearbyTransitApiCache : NearbyTransitApiCache {
    private val buckets = linkedMapOf<String, CachedNearbyTransitBucket>()
    private val accessedAt = hashMapOf<String, Long>()

    fun bucketCount(): Int = buckets.size

    fun clear() = buckets.clear()

    override suspend fun getBucket(
        key: NearbyTransitCacheKey,
        minFetchedAtEpochMillis: Long,
        accessedAtEpochMillis: Long,
    ): CachedNearbyTransitBucket? {
        val existing = buckets[key.storageKey]
        return when {
            existing == null -> null
            existing.fetchedAtEpochMillis < minFetchedAtEpochMillis -> {
                buckets.remove(key.storageKey)
                null
            }
            else -> {
                accessedAt[key.storageKey] = accessedAtEpochMillis
                existing
            }
        }
    }

    override suspend fun putBucket(
        bucket: CachedNearbyTransitBucket,
        minFetchedAtEpochMillis: Long,
        maxBuckets: Int,
    ) {
        buckets[bucket.key.storageKey] = bucket
        accessedAt[bucket.key.storageKey] = bucket.fetchedAtEpochMillis
        pruneExpired(minFetchedAtEpochMillis)
        val keepKeys = buckets.values
            .sortedWith(
                compareByDescending<CachedNearbyTransitBucket> { accessedAt.getValue(it.key.storageKey) }
                    .thenByDescending { it.fetchedAtEpochMillis }
                    .thenBy { it.key.storageKey },
            )
            .take(maxBuckets)
            .mapTo(hashSetOf()) { it.key.storageKey }
        buckets.keys.retainAll(keepKeys)
    }

    override suspend fun pruneExpired(minFetchedAtEpochMillis: Long) {
        buckets.entries.removeIf { it.value.fetchedAtEpochMillis < minFetchedAtEpochMillis }
    }
}
