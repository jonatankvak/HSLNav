package com.proj.hslnav.core.database.cache

import android.database.SQLException
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomApiCacheMetadataStoreTest {
    @get:Rule
    internal val database = InMemoryDatabaseRule()
    private val catalogs = RoomModeStopCatalogApiCache(database.room.modeStopCatalogCacheDao())
    private val nearby = RoomNearbyTransitApiCache(database.room.nearbyTransitCacheDao())
    private val store = RoomApiCacheMetadataStore(database.room.apiCacheMetadataDao())

    @Test
    fun givesTheNewestTimeOfEachCache() = runTest {
        assertEquals(ApiCacheTimestamps(null, null), timestamps())

        cacheCatalog(TrackedMode.METRO, updatedAt = 2_000L)
        cacheCatalog(TrackedMode.FERRY, updatedAt = 1_000L)
        assertEquals(ApiCacheTimestamps(2_000L, null), timestamps())

        cacheNearby(radiusMeters = 400, fetchedAt = 3_000L)
        cacheNearby(radiusMeters = 800, fetchedAt = 4_000L)
        assertEquals(ApiCacheTimestamps(2_000L, 4_000L), timestamps())
    }

    @Test
    fun timesThatAreNotPositiveCountAsMissing() = runTest {
        cacheCatalog(TrackedMode.METRO, updatedAt = 0L)
        cacheNearby(radiusMeters = 800, fetchedAt = -5L)

        assertEquals(ApiCacheTimestamps(null, null), timestamps())
    }

    @Test
    fun anUnreadableCatalogCacheDoesNotHideTheNearbyTime() = runTest {
        cacheEverything()
        breakCatalogCache()

        assertEquals(ApiCacheTimestamps(null, 3_000L), timestamps())
    }

    @Test
    fun anUnreadableNearbyCacheDoesNotHideTheCatalogTime() = runTest {
        cacheEverything()
        breakNearbyCache()

        assertEquals(ApiCacheTimestamps(2_000L, null), timestamps())
    }

    @Test
    fun failsWhenBothCachesAreUnreadable() = runTest {
        cacheEverything()
        breakCatalogCache()
        breakNearbyCache()

        val failure = runCatching { timestamps() }.exceptionOrNull()

        assertTrue("Expected SQLException, got $failure", failure is SQLException)
    }

    private suspend fun timestamps(): ApiCacheTimestamps = store.observeCacheTimestamps().first()

    private suspend fun cacheEverything() {
        cacheCatalog(TrackedMode.METRO, updatedAt = 2_000L)
        cacheNearby(radiusMeters = 800, fetchedAt = 3_000L)
    }

    private suspend fun breakCatalogCache() =
        database.execute("ALTER TABLE mode_stop_catalog_locations RENAME COLUMN updatedAtEpochMillis TO gone")

    private suspend fun breakNearbyCache() =
        database.execute("ALTER TABLE nearby_transit_cache_buckets RENAME COLUMN fetchedAtEpochMillis TO gone")

    private suspend fun cacheCatalog(mode: TrackedMode, updatedAt: Long) = catalogs.replaceModeStopCatalog(
        ModeStopCatalog(
            mode = mode,
            locations = listOf(
                TransitLocation(
                    id = "HSL:1",
                    name = "Kamppi",
                    position = GeoPoint(60.1689, 24.9317),
                    kind = TransitLocationKind.STATION,
                    modes = setOf(TransitMode.METRO),
                ),
            ),
            updatedAtEpochMillis = updatedAt,
            source = ModeStopCatalogSource.REMOTE,
        ),
    )

    private suspend fun cacheNearby(radiusMeters: Int, fetchedAt: Long) = nearby.putBucket(
        bucket = CachedNearbyTransitBucket(
            key = NearbyTransitCacheKey(601_700, 249_380, radiusMeters),
            fetchedAtEpochMillis = fetchedAt,
            items = emptyList(),
        ),
        minFetchedAtEpochMillis = Long.MIN_VALUE,
        maxBuckets = 25,
    )
}
