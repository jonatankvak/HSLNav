package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketWithItems
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheItemEntity
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomNearbyTransitApiCacheTest {
    private val key = NearbyTransitCacheKey(bucketLatE4 = 601_700, bucketLonE4 = 249_380, radiusMeters = 800)
    private val platform = NearbyTransitItem(
        location = TransitLocation(
            id = "HSL:platform-1",
            name = "Rautatientori 1",
            position = GeoPoint(60.1712, 24.9414),
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM, TransitMode.METRO),
        ),
        walkingDistanceMeters = 90,
        parentStation = TransitLocation(
            id = "HSL:station-1",
            name = "Rautatientori",
            position = GeoPoint(60.1710, 24.9410),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO),
        ),
    )
    private val platformRow = NearbyTransitCacheItemEntity(
        bucketKey = "601700:249380:800",
        sequenceIndex = 0,
        locationId = "HSL:platform-1",
        name = "Rautatientori 1",
        latitude = 60.1712,
        longitude = 24.9414,
        kind = "STOP",
        modesCsv = "METRO,TRAM",
        walkingDistanceMeters = 90,
        parentStationId = "HSL:station-1",
        parentStationName = "Rautatientori",
        parentStationLatitude = 60.1710,
        parentStationLongitude = 24.9410,
        parentStationModesCsv = "METRO",
    )

    @Test
    fun roundTripsItemsIncludingParentStationAndPreservesOrder() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val apiCache = RoomNearbyTransitApiCache(dao)
        val stop = NearbyTransitItem(
            location = TransitLocation(
                id = "HSL:stop-2",
                name = "Lasipalatsi",
                position = GeoPoint(60.1700, 24.9367),
                kind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.TRAM),
            ),
            walkingDistanceMeters = 180,
        )
        val bucket = CachedNearbyTransitBucket(key, fetchedAtEpochMillis = 10_000L, items = listOf(platform, stop))

        apiCache.putBucket(bucket = bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        assertEquals(10_000L, dao.getBucketWithItems(key.storageKey)?.bucket?.lastAccessedAtEpochMillis)
        val loaded = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 5_000L,
            accessedAtEpochMillis = 20_000L,
        )

        assertEquals(bucket, loaded)
        assertEquals(20_000L, dao.getBucketWithItems(key.storageKey)?.bucket?.lastAccessedAtEpochMillis)
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val bucket = CachedNearbyTransitBucket(key, fetchedAtEpochMillis = 10_000L, items = listOf(platform))

        RoomNearbyTransitApiCache(dao).putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)

        assertEquals(listOf(platformRow), dao.getBucketWithItems("601700:249380:800")?.items)
    }

    @Test
    fun unknownNamesAndIncompleteStationsFallBack() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val apiCache = RoomNearbyTransitApiCache(dao)
        apiCache.putBucket(emptyBucket(key, fetchedAt = 1_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        dao.insertItems(
            listOf(platformRow.copy(kind = "PIER", modesCsv = "HOVERCRAFT", parentStationLongitude = null)),
        )

        val item = apiCache.getBucket(
            key,
            minFetchedAtEpochMillis = 0L,
            accessedAtEpochMillis = 1_000L,
        )?.items?.single()

        assertEquals(TransitLocationKind.STOP, item?.location?.kind)
        assertEquals(setOf(TransitMode.OTHER), item?.location?.modes)
        assertNull(item?.parentStation)
    }

    @Test
    fun expiredBucketIsDeletedAndReturnsNullOnRead() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val apiCache = RoomNearbyTransitApiCache(dao)
        apiCache.putBucket(
            bucket = emptyBucket(key, fetchedAt = 1_000L),
            minFetchedAtEpochMillis = 0L,
            maxBuckets = 25,
        )

        val result = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 2_000L,
            accessedAtEpochMillis = 5_000L,
        )

        assertNull(result)
        assertEquals(0, dao.bucketCount())
    }

    @Test
    fun lruTrimEvictsLeastRecentlyAccessedBucket() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val apiCache = RoomNearbyTransitApiCache(dao)
        val keyA = NearbyTransitCacheKey(601_700, 249_380, 800)
        val keyB = NearbyTransitCacheKey(601_705, 249_380, 800)
        val keyC = NearbyTransitCacheKey(601_710, 249_380, 800)

        apiCache.putBucket(emptyBucket(keyA, fetchedAt = 1_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 2)
        apiCache.putBucket(emptyBucket(keyB, fetchedAt = 2_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 2)
        // Touch A so B becomes least recently accessed
        apiCache.getBucket(keyA, minFetchedAtEpochMillis = 0L, accessedAtEpochMillis = 3_000L)
        apiCache.putBucket(emptyBucket(keyC, fetchedAt = 4_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 2)

        assertEquals(keyA, apiCache.getBucket(keyA, 0L, 5_000L)?.key)
        assertNull(apiCache.getBucket(keyB, 0L, 5_000L))
        assertEquals(keyC, apiCache.getBucket(keyC, 0L, 5_000L)?.key)
    }

    @Test
    fun conditionalExpiredDeleteDoesNotRemoveNewerConcurrentBucket() = runTest {
        val dao = FakeNearbyTransitCacheDao()
        val apiCache = RoomNearbyTransitApiCache(dao)

        apiCache.putBucket(emptyBucket(key, fetchedAt = 1_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        // Simulate a concurrent writer replacing the expired row with a fresher one right after read
        dao.onBeforeConditionalDelete = {
            apiCache.putBucket(emptyBucket(key, fetchedAt = 5_000L), minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        }

        val expiredRead = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 2_000L,
            accessedAtEpochMillis = 6_000L,
        )

        assertNull(expiredRead)
        val surviving = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 2_000L,
            accessedAtEpochMillis = 7_000L,
        )
        assertEquals(5_000L, surviving?.fetchedAtEpochMillis)
    }

    private fun emptyBucket(key: NearbyTransitCacheKey, fetchedAt: Long) = CachedNearbyTransitBucket(
        key = key,
        fetchedAtEpochMillis = fetchedAt,
        items = emptyList(),
    )
}

private class FakeNearbyTransitCacheDao : NearbyTransitCacheDao {
    private val buckets = linkedMapOf<String, NearbyTransitCacheBucketEntity>()
    private val itemsByBucket = linkedMapOf<String, List<NearbyTransitCacheItemEntity>>()
    var onBeforeConditionalDelete: (suspend () -> Unit)? = null

    fun bucketCount(): Int = buckets.size

    override suspend fun getBucketWithItems(bucketKey: String): NearbyTransitCacheBucketWithItems? {
        val bucket = buckets[bucketKey] ?: return null
        return NearbyTransitCacheBucketWithItems(
            bucket = bucket,
            items = itemsByBucket[bucketKey].orEmpty(),
        )
    }

    override suspend fun touchBucket(bucketKey: String, accessedAtEpochMillis: Long) {
        val existing = buckets[bucketKey] ?: return
        buckets[bucketKey] = existing.copy(lastAccessedAtEpochMillis = accessedAtEpochMillis)
    }

    override suspend fun deleteBucket(bucketKey: String) {
        buckets.remove(bucketKey)
        itemsByBucket.remove(bucketKey)
    }

    override suspend fun deleteBucketIfExpired(
        bucketKey: String,
        minFetchedAtEpochMillis: Long,
    ) {
        val hook = onBeforeConditionalDelete
        onBeforeConditionalDelete = null
        hook?.invoke()
        val existing = buckets[bucketKey] ?: return
        if (existing.fetchedAtEpochMillis < minFetchedAtEpochMillis) {
            buckets.remove(bucketKey)
            itemsByBucket.remove(bucketKey)
        }
    }

    override suspend fun deleteExpiredBuckets(minFetchedAtEpochMillis: Long) {
        val expiredKeys = buckets.values
            .filter { it.fetchedAtEpochMillis < minFetchedAtEpochMillis }
            .map(NearbyTransitCacheBucketEntity::bucketKey)
        expiredKeys.forEach { key ->
            buckets.remove(key)
            itemsByBucket.remove(key)
        }
    }

    override suspend fun trimToMaxBuckets(maxBuckets: Int) {
        val keepKeys = buckets.values
            .sortedWith(
                compareByDescending<NearbyTransitCacheBucketEntity> { it.lastAccessedAtEpochMillis }
                    .thenByDescending { it.fetchedAtEpochMillis }
                    .thenBy { it.bucketKey },
            )
            .take(maxBuckets)
            .mapTo(hashSetOf(), NearbyTransitCacheBucketEntity::bucketKey)
        val dropKeys = buckets.keys.filterNot { it in keepKeys }
        dropKeys.forEach { key ->
            buckets.remove(key)
            itemsByBucket.remove(key)
        }
    }

    override suspend fun insertBucket(bucket: NearbyTransitCacheBucketEntity) {
        buckets[bucket.bucketKey] = bucket
    }

    override suspend fun insertItems(items: List<NearbyTransitCacheItemEntity>) {
        items.groupBy(NearbyTransitCacheItemEntity::bucketKey).forEach { (key, grouped) ->
            itemsByBucket[key] = grouped
        }
    }
}
