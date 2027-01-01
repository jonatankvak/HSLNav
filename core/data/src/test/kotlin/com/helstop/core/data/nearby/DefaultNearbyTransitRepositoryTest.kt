package com.helstop.core.data.nearby

import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.common.diagnostics.Diagnostics
import com.helstop.core.data.DeviceClock
import com.helstop.core.database.InMemoryDatabaseRule
import com.helstop.core.database.cache.CachedNearbyTransitBucket
import com.helstop.core.database.cache.NearbyTransitApiCache
import com.helstop.core.database.cache.NearbyTransitCacheKey
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.network.NetworkFailure
import com.helstop.core.network.nearby.NearbyTransitRemoteSource
import com.helstop.core.network.nearby.NetworkNearbyTransitData
import com.helstop.core.network.nearby.NetworkNearbyTransitEntry
import com.helstop.core.testing.fakes.FakeClock
import com.helstop.core.testing.fakes.FakeDiagnostics
import java.net.SocketTimeoutException
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DefaultNearbyTransitRepositoryTest {
    @get:Rule
    val database = InMemoryDatabaseRule()
    private val bundledAssetSource = BundledNearbyTransitAssetSource(Dispatchers.Unconfined)

    @Test
    fun returnsRemoteItemsAndSendsSnappedCoordinates() = runTest {
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(
                entries = listOf(
                    NetworkNearbyTransitEntry(
                        location = TransitLocation(
                            id = "HSL:1000001",
                            name = "Central",
                            position = GeoPoint(60.17, 24.94),
                            kind = TransitLocationKind.STATION,
                            modes = setOf(TransitMode.COMMUTER_RAIL, TransitMode.METRO),
                        ),
                        walkingDistanceMeters = 140,
                    ),
                ),
            )
        }
        val repository = createRepository(
            remoteSource = remoteSource,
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
    fun remoteAndCachedStopsAreGroupedIntoTheirStationsNearestFirst() = runTest {
        val station = location("HSL:station", "Rautatientori", TransitLocationKind.STATION, TransitMode.METRO)
        fun platform(id: String, mode: TransitMode, distance: Int) = NetworkNearbyTransitEntry(
            location = location(id, "Rautatientori laituri", TransitLocationKind.STOP, mode),
            walkingDistanceMeters = distance,
            parentStation = station,
        )
        val stop = location("HSL:stop", "Lasipalatsi", TransitLocationKind.STOP, TransitMode.TRAM)
        val farStop = location("HSL:far", "Kamppi", TransitLocationKind.STOP, TransitMode.BUS)
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(
                entries = listOf(
                    NetworkNearbyTransitEntry(farStop, walkingDistanceMeters = 300),
                    NetworkNearbyTransitEntry(station, walkingDistanceMeters = 180),
                    NetworkNearbyTransitEntry(stop, walkingDistanceMeters = 110),
                    platform("HSL:platform-1", TransitMode.TRAM, distance = 130),
                    platform("HSL:platform-2", TransitMode.COMMUTER_RAIL, distance = 95),
                ),
            )
        }
        val repository = createRepository(remoteSource, bundledAssetSource, FakeClock { 1_000_000L })

        val remote = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()
        val cached = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()

        val allModes = setOf(TransitMode.METRO, TransitMode.TRAM, TransitMode.COMMUTER_RAIL)
        val expected = listOf(
            NearbyTransitItem(station.copy(modes = allModes), walkingDistanceMeters = 95),
            NearbyTransitItem(stop, walkingDistanceMeters = 110),
            NearbyTransitItem(farStop, walkingDistanceMeters = 300),
        )
        assertEquals(expected, remote.items)
        assertEquals(expected, cached.items)
        assertEquals(1, remoteSource.queries.size)
    }

    @Test
    fun aStationIsFoundThroughItsPlatformsAloneAndRepeatedStopsCountOnce() = runTest {
        val station = location("HSL:station", "Rautatientori", TransitLocationKind.STATION, TransitMode.METRO)
        val platform = location("HSL:platform", "Laituri", TransitLocationKind.STOP, TransitMode.METRO)
        val stop = location("HSL:stop", "Lasipalatsi", TransitLocationKind.STOP, TransitMode.TRAM)
        val repository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
                NetworkNearbyTransitData(
                    entries = listOf(
                        NetworkNearbyTransitEntry(platform, walkingDistanceMeters = 90, parentStation = station),
                        NetworkNearbyTransitEntry(stop, walkingDistanceMeters = 200),
                        NetworkNearbyTransitEntry(
                            stop.copy(modes = setOf(TransitMode.BUS)),
                            walkingDistanceMeters = 150,
                        ),
                    ),
                )
            },
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        assertEquals(
            listOf(
                NearbyTransitItem(station, walkingDistanceMeters = 90),
                NearbyTransitItem(stop.copy(modes = setOf(TransitMode.TRAM, TransitMode.BUS)), 150),
            ),
            repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow().items,
        )
    }

    @Test
    fun loadingLeavesTheThreadOfTheCaller() = runTest {
        val background = StandardTestDispatcher(testScheduler)
        val usedDispatchers = mutableListOf<ContinuationInterceptor?>()
        val repository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
                usedDispatchers += currentCoroutineContext()[ContinuationInterceptor]
                sampleNetworkResponse("HSL:1")
            },
            apiCache = object : NearbyTransitApiCache by database.nearbyTransit {
                // Stops are saved after Station Grouping, so this also covers the grouping.
                override suspend fun putBucket(
                    bucket: CachedNearbyTransitBucket,
                    minFetchedAtEpochMillis: Long,
                    maxBuckets: Int,
                ) {
                    usedDispatchers += currentCoroutineContext()[ContinuationInterceptor]
                    database.nearbyTransit.putBucket(bucket, minFetchedAtEpochMillis, maxBuckets)
                }
            },
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
            dispatcher = background,
        )

        repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow()

        assertEquals(listOf<ContinuationInterceptor?>(background, background), usedDispatchers)
    }

    @Test
    fun jitteredCoordinatesWithinSameBucketHitFreshCache() = runTest {
        var now = 100_000L
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            sampleNetworkResponse("HSL:cached-1")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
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
            NetworkNearbyTransitData(entries = emptyList(), cacheable = true)
        }
        val repository = createRepository(
            remoteSource = remoteSource,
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
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()

        // Advance beyond 15m fresh TTL but within 24h stale window
        now += NEARBY_FRESH_TTL_MILLIS + 60_000L
        failure = NetworkFailure.Transport(IllegalStateException())
        val fromTransport = repository.getNearbyTransit(60.3168, 24.9686, 800).getOrThrow()
        assertEquals("HSL:stale-ok", fromTransport.items.single().location.id)
        assertTrue(fromTransport.isOfflineFallback)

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
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        // Vantaa Airport — outside the bundled central-Helsinki snapshot
        val result = repository.getNearbyTransit(60.3168, 24.9686, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.Connection)
    }

    @Test
    fun serverFailureOnCacheMissOutsideBundledAreaIsNotAConnectionError() = runTest {
        val repository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(
                NetworkFailure.Http(statusCode = 503, retryAfterSeconds = null, cause = IllegalStateException()),
            ),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )

        val failure = repository.getNearbyTransit(60.3168, 24.9686, 800).exceptionOrNull()

        assertEquals(503, (failure as NearbyTransitFailure.ServiceUnavailable).statusCode)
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
        val repository = createRepository(
            remoteSource = remoteSource,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        // Seed cache for central Helsinki
        repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        now += NEARBY_FRESH_TTL_MILLIS + 1L

        failure = NetworkFailure.Http(statusCode = 429, retryAfterSeconds = 45, cause = IllegalStateException())
        val whenRateLimited = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertEquals("HSL:cached", whenRateLimited.items.single().location.id)
        assertTrue(whenRateLimited.isOfflineFallback)

        failure = NetworkFailure.Http(statusCode = 403, retryAfterSeconds = null, cause = IllegalStateException())
        val whenForbidden = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertEquals("HSL:cached", whenForbidden.items.single().location.id)
        assertTrue(whenForbidden.isOfflineFallback)

        // On a cache miss (even in central Helsinki), 429 and 401/403 must surface instead of bundled fallback
        now += NEARBY_STALE_TTL_MILLIS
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
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val badRequestResult = badRequestRepo.getNearbyTransit(60.1699, 24.9384, 800)
        assertTrue(badRequestResult.exceptionOrNull() is NearbyTransitFailure.RequestRejected)

        val invalidPayloadRepo = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.InvalidPayload("data")),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val invalidPayloadResult = invalidPayloadRepo.getNearbyTransit(60.1699, 24.9384, 800)
        assertTrue(invalidPayloadResult.exceptionOrNull() is NearbyTransitFailure.InvalidResponse)
    }

    @Test
    fun capsCacheAt25LruBuckets() = runTest {
        var now = 1_000_000L
        val remoteSource = RecordingNearbyTransitRemoteSource { lat, _, _ ->
            sampleNetworkResponse("HSL:$lat")
        }
        val repository = createRepository(
            remoteSource = remoteSource,
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { now },
        )

        suspend fun visit(place: Int) {
            now += 1_000L
            repository.getNearbyTransit(60.10 + place * 0.002, 24.94, 800).getOrThrow()
        }
        repeat(NEARBY_MAX_CACHED_BUCKETS) { visit(it) }
        // Place 0 was fetched first, but after this place 1 is the one that was not used for the longest time.
        visit(0)
        visit(NEARBY_MAX_CACHED_BUCKETS)
        remoteSource.queries.clear()

        (0..NEARBY_MAX_CACHED_BUCKETS).filter { it != 1 }.forEach { visit(it) }
        assertEquals("the other 25 places are still cached", 0, remoteSource.queries.size)
        visit(1)
        assertEquals(1, remoteSource.queries.size)
    }

    @Test
    fun rejectsInvalidInputBeforeCallingNetwork() = runTest {
        val remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ ->
            NetworkNearbyTransitData(emptyList())
        }
        val result = createRepository(
            remoteSource = remoteSource,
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
            bundledAssetSource = bundledAssetSource,
            clock = DeviceClock(),
        ).getNearbyTransit(60.17, 24.94, 800)
    }

    @Test
    fun cacheReadSqlExceptionFallsThroughToRemoteAndFallback() = runTest {
        var remoteId = "HSL:cached"
        val onlineRepository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse(remoteId) },
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        onlineRepository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        // Reading a cached bucket also saves when it was used, so from now on every cache hit fails.
        database.failUpdatesOf("nearby_transit_cache_buckets")
        remoteId = "HSL:remote-ok"

        val onlineData = onlineRepository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertEquals("HSL:remote-ok", onlineData.items.single().location.id)
        assertFalse(onlineData.isOfflineFallback)

        val offlineRepository = createRepository(
            remoteSource = FailingNearbyTransitRemoteSource(NetworkFailure.Transport(IllegalStateException())),
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        val fallbackData = offlineRepository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        assertTrue(fallbackData.isOfflineFallback)
        assertTrue(fallbackData.items.isNotEmpty())
    }

    @Test
    fun cacheWriteSqlExceptionStillReturnsFetchedRemoteDataAndKeepsTheOldBucket() = runTest {
        var remoteId = "HSL:old"
        val repository = createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse(remoteId) },
            bundledAssetSource = bundledAssetSource,
            clock = FakeClock { 1_000_000L },
        )
        repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()
        database.failInsertsInto("nearby_transit_cache_items")
        remoteId = "HSL:fresh"

        val data = repository.getNearbyTransit(60.1699, 24.9384, 800, forceRefresh = true).getOrThrow()
        val cached = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()

        assertEquals("HSL:fresh", data.items.single().location.id)
        assertFalse(data.isOfflineFallback)
        assertEquals("HSL:old", cached.items.single().location.id)
    }

    @Test(expected = CancellationException::class)
    fun cancellationDuringCacheReadIsNotSwallowed() = runTest {
        val cancellingCache = object : NearbyTransitApiCache by database.nearbyTransit {
            override suspend fun getBucket(
                key: NearbyTransitCacheKey,
                minFetchedAtEpochMillis: Long,
                accessedAtEpochMillis: Long,
            ): CachedNearbyTransitBucket? = throw CancellationException("cancelled")
        }
        createRepository(
            remoteSource = RecordingNearbyTransitRemoteSource { _, _, _ -> sampleNetworkResponse("HSL:unused") },
            apiCache = cancellingCache,
            bundledAssetSource = bundledAssetSource,
            clock = DeviceClock(),
        ).getNearbyTransit(60.17, 24.94, 800)
    }

    private fun createRepository(
        remoteSource: NearbyTransitRemoteSource,
        bundledAssetSource: BundledNearbyTransitAssetSource,
        clock: DeviceClock,
        apiCache: NearbyTransitApiCache = database.nearbyTransit,
        diagnostics: Diagnostics = FakeDiagnostics(),
        dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    ) = DefaultNearbyTransitRepository(
        remoteSource,
        apiCache,
        bundledAssetSource,
        clock,
        diagnostics,
        dispatcher,
    )

    private fun location(id: String, name: String, kind: TransitLocationKind, mode: TransitMode) =
        TransitLocation(id, name, GeoPoint(60.17, 24.94), kind, modes = setOf(mode))

    private fun sampleNetworkResponse(
        id: String,
        cacheable: Boolean = true,
    ): NetworkNearbyTransitData = NetworkNearbyTransitData(
        entries = listOf(
            NetworkNearbyTransitEntry(
                location = TransitLocation(
                    id = id,
                    name = id,
                    position = GeoPoint(60.17, 24.94),
                    kind = TransitLocationKind.STOP,
                    modes = setOf(TransitMode.BUS),
                ),
                walkingDistanceMeters = 120,
            ),
        ),
        cacheable = cacheable,
    )
}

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
