package com.proj.hslnav.core.data.attribution

import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.database.cache.ApiCacheTimestamps
import com.proj.hslnav.core.database.cache.CachedNearbyTransitBucket
import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import com.proj.hslnav.core.model.TransitDataFreshness
import com.proj.hslnav.core.testing.fixtures.sampleModeStopCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DefaultDataAttributionRepositoryTest {
    @get:Rule
    val database = InMemoryDatabaseRule(Dispatchers.Unconfined)
    private val repository = DefaultDataAttributionRepository(database.apiCacheMetadata)

    @Test
    fun bundledOnlyFallback_whenNoLiveCacheTimestampsExist() = runTest {
        val freshness = repository.observeTransitDataFreshness().first()

        assertFalse(freshness.hasLiveTransitData)
        assertNull(freshness.latestTransitDataReceivedAtEpochMillis)
        assertNull(freshness.modeStopCatalogReceivedAtEpochMillis)
        assertNull(freshness.nearbyTransitReceivedAtEpochMillis)
        assertEquals(TransitDataFreshness.BUNDLED_HSL_GTFS_FEED_VERSION, freshness.bundledSnapshotFeedVersion)
    }

    @Test
    fun picksLatestTimestampAcrossCatalogAndNearbyCaches() = runTest {
        val catalogTime = 1_798_310_000_000L
        val nearbyTime = 1_798_320_000_000L
        cacheCatalog(updatedAt = catalogTime)
        cacheNearbyTransit(fetchedAt = nearbyTime)

        val freshness = repository.observeTransitDataFreshness().first()

        assertTrue(freshness.hasLiveTransitData)
        assertEquals(nearbyTime, freshness.latestTransitDataReceivedAtEpochMillis)
        assertEquals(catalogTime, freshness.modeStopCatalogReceivedAtEpochMillis)
        assertEquals(nearbyTime, freshness.nearbyTransitReceivedAtEpochMillis)
    }

    @Test
    fun usesSinglePresentCacheTimestampAndUpdatesReactively() = runTest {
        val catalogTime = 1_798_315_000_000L
        cacheCatalog(updatedAt = catalogTime)
        val observed = repository.observeTransitDataFreshness().produceIn(backgroundScope)

        val catalogOnly = observed.receive()
        assertEquals(catalogTime, catalogOnly.latestTransitDataReceivedAtEpochMillis)
        assertEquals(catalogTime, catalogOnly.modeStopCatalogReceivedAtEpochMillis)
        assertNull(catalogOnly.nearbyTransitReceivedAtEpochMillis)

        removeCatalog()
        assertFalse(observed.receive().hasLiveTransitData)

        val nearbyTime = 1_798_319_000_000L
        cacheNearbyTransit(fetchedAt = nearbyTime)
        val nearbyOnly = observed.receive()
        assertEquals(nearbyTime, nearbyOnly.latestTransitDataReceivedAtEpochMillis)
        assertNull(nearbyOnly.modeStopCatalogReceivedAtEpochMillis)
        assertEquals(nearbyTime, nearbyOnly.nearbyTransitReceivedAtEpochMillis)
    }

    @Test
    fun mapperTreatsNonPositiveTimestampsAsMissing() {
        val freshness = ApiCacheTimestamps(
            modeStopCatalogUpdatedAtEpochMillis = 0L,
            nearbyTransitFetchedAtEpochMillis = -100L,
        ).toTransitDataFreshness()

        assertFalse(freshness.hasLiveTransitData)
        assertNull(freshness.latestTransitDataReceivedAtEpochMillis)
        assertNull(freshness.modeStopCatalogReceivedAtEpochMillis)
        assertNull(freshness.nearbyTransitReceivedAtEpochMillis)
    }

    private suspend fun cacheCatalog(updatedAt: Long) = database.modeStopCatalogs.replaceModeStopCatalog(
        sampleModeStopCatalog(updatedAtEpochMillis = updatedAt),
    )

    private suspend fun removeCatalog() =
        database.modeStopCatalogs.replaceModeStopCatalog(sampleModeStopCatalog(locations = emptyList()))

    private suspend fun cacheNearbyTransit(fetchedAt: Long) = database.nearbyTransit.putBucket(
        bucket = CachedNearbyTransitBucket(
            key = NearbyTransitCacheKey(bucketLatE4 = 601_700, bucketLonE4 = 249_380, radiusMeters = 800),
            fetchedAtEpochMillis = fetchedAt,
            items = emptyList(),
        ),
        minFetchedAtEpochMillis = 0L,
        maxBuckets = 25,
    )
}
