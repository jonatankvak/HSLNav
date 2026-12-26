package com.proj.hslnav.core.data.attribution

import com.proj.hslnav.core.database.cache.ApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.ApiCacheTimestamps
import com.proj.hslnav.core.model.TransitDataFreshness
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultDataAttributionRepositoryTest {
    @Test
    fun bundledOnlyFallback_whenNoLiveCacheTimestampsExist() = runTest {
        val store = FakeApiCacheMetadataStore()
        val repository = DefaultDataAttributionRepository(store)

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
        val store = FakeApiCacheMetadataStore(
            ApiCacheTimestamps(
                modeStopCatalogUpdatedAtEpochMillis = catalogTime,
                nearbyTransitFetchedAtEpochMillis = nearbyTime,
            ),
        )
        val repository = DefaultDataAttributionRepository(store)

        val freshness = repository.observeTransitDataFreshness().first()

        assertTrue(freshness.hasLiveTransitData)
        assertEquals(nearbyTime, freshness.latestTransitDataReceivedAtEpochMillis)
        assertEquals(catalogTime, freshness.modeStopCatalogReceivedAtEpochMillis)
        assertEquals(nearbyTime, freshness.nearbyTransitReceivedAtEpochMillis)
    }

    @Test
    fun usesSinglePresentCacheTimestampAndUpdatesReactively() = runTest {
        val catalogTime = 1_798_315_000_000L
        val store = FakeApiCacheMetadataStore(
            ApiCacheTimestamps(
                modeStopCatalogUpdatedAtEpochMillis = catalogTime,
                nearbyTransitFetchedAtEpochMillis = null,
            ),
        )
        val repository = DefaultDataAttributionRepository(store)

        val catalogOnly = repository.observeTransitDataFreshness().first()
        assertEquals(catalogTime, catalogOnly.latestTransitDataReceivedAtEpochMillis)
        assertEquals(catalogTime, catalogOnly.modeStopCatalogReceivedAtEpochMillis)
        assertNull(catalogOnly.nearbyTransitReceivedAtEpochMillis)

        val nearbyTime = 1_798_319_000_000L
        store.timestamps.value = ApiCacheTimestamps(
            modeStopCatalogUpdatedAtEpochMillis = null,
            nearbyTransitFetchedAtEpochMillis = nearbyTime,
        )
        val nearbyOnly = repository.observeTransitDataFreshness().first()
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
}

private class FakeApiCacheMetadataStore(
    initial: ApiCacheTimestamps = ApiCacheTimestamps(null, null),
) : ApiCacheMetadataStore {
    val timestamps = MutableStateFlow(initial)

    override fun observeCacheTimestamps(): Flow<ApiCacheTimestamps> = timestamps
}
