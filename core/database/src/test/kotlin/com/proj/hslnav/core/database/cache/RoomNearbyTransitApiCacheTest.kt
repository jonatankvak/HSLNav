package com.proj.hslnav.core.database.cache

import android.database.SQLException
import com.proj.hslnav.core.database.InMemoryDatabaseRule
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RoomNearbyTransitApiCacheTest {
    @get:Rule
    internal val database = InMemoryDatabaseRule()
    private val apiCache = RoomNearbyTransitApiCache(database.room.nearbyTransitCacheDao())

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
    private val stop = NearbyTransitItem(
        location = TransitLocation(
            id = "HSL:stop-2",
            name = "Lasipalatsi",
            position = GeoPoint(60.1700, 24.9367),
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
        ),
        walkingDistanceMeters = 180,
    )
    private val bucket = CachedNearbyTransitBucket(key, fetchedAtEpochMillis = 10_000L, items = listOf(platform, stop))

    @Test
    fun roundTripsItemsIncludingParentStationAndPreservesOrder() = runTest {
        apiCache.putBucket(bucket = bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        assertEquals("10000", lastAccessedAt())
        val loaded = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 5_000L,
            accessedAtEpochMillis = 20_000L,
        )

        assertEquals(bucket, loaded)
        assertEquals("20000", lastAccessedAt())
    }

    @Test
    fun theSequenceDecidesTheOrderAndNotTheRows() = runTest {
        apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        database.execute("UPDATE nearby_transit_cache_items SET sequenceIndex = -sequenceIndex")

        assertEquals(listOf(stop, platform), apiCache.getBucket(key, 0L, 20_000L)?.items)
    }

    @Test
    fun rowsKeepTheFormatOfEarlierVersions() = runTest {
        apiCache.putBucket(bucket.copy(items = listOf(platform)), minFetchedAtEpochMillis = 0L, maxBuckets = 25)

        assertEquals(
            listOf(
                mapOf(
                    "bucketKey" to "601700:249380:800",
                    "bucketLatE4" to "601700",
                    "bucketLonE4" to "249380",
                    "radiusMeters" to "800",
                    "fetchedAtEpochMillis" to "10000",
                    "lastAccessedAtEpochMillis" to "10000",
                ),
            ),
            database.rows(BUCKETS),
        )
        assertEquals(
            listOf(
                mapOf(
                    "bucketKey" to "601700:249380:800",
                    "sequenceIndex" to "0",
                    "locationId" to "HSL:platform-1",
                    "name" to "Rautatientori 1",
                    "latitude" to "60.1712",
                    "longitude" to "24.9414",
                    "kind" to "STOP",
                    "modesCsv" to "METRO,TRAM",
                    "walkingDistanceMeters" to "90",
                    "parentStationId" to "HSL:station-1",
                    "parentStationName" to "Rautatientori",
                    "parentStationLatitude" to "60.171",
                    "parentStationLongitude" to "24.941",
                    "parentStationModesCsv" to "METRO",
                ),
            ),
            database.rows(ITEMS),
        )
    }

    @Test
    fun unknownNamesAndIncompleteStationsFallBack() = runTest {
        apiCache.putBucket(bucket.copy(items = listOf(platform)), minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        database.execute(
            "UPDATE nearby_transit_cache_items SET kind = 'PIER', modesCsv = 'HOVERCRAFT', " +
                "parentStationLongitude = NULL",
        )

        val item = apiCache.getBucket(
            key,
            minFetchedAtEpochMillis = 0L,
            accessedAtEpochMillis = 10_000L,
        )?.items?.single()

        assertEquals(TransitLocationKind.STOP, item?.location?.kind)
        assertEquals(setOf(TransitMode.OTHER), item?.location?.modes)
        assertNull(item?.parentStation)
    }

    @Test
    fun puttingABucketAgainReplacesItsItems() = runTest {
        apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        val newer = bucket.copy(fetchedAtEpochMillis = 11_000L, items = listOf(stop))
        apiCache.putBucket(newer, minFetchedAtEpochMillis = 0L, maxBuckets = 25)

        assertEquals(newer, apiCache.getBucket(key, 0L, 12_000L))
        assertEquals(1, database.rows(ITEMS).size)
    }

    @Test
    fun aFailedReplacementKeepsTheOldBucket() = runTest {
        apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        database.failInsertsInto(ITEMS)

        val failure = runCatching {
            apiCache.putBucket(
                bucket.copy(fetchedAtEpochMillis = 11_000L),
                minFetchedAtEpochMillis = 0L,
                maxBuckets = 25,
            )
        }

        assertTrue("$failure", failure.exceptionOrNull() is SQLException)
        assertEquals(bucket, apiCache.getBucket(key, 0L, 12_000L))
    }

    @Test
    fun expiredBucketIsDeletedWithItsItemsAndReturnsNullOnRead() = runTest {
        apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)

        val result = apiCache.getBucket(
            key = key,
            minFetchedAtEpochMillis = 10_001L,
            accessedAtEpochMillis = 15_000L,
        )

        assertNull(result)
        assertEquals(0, database.rows(BUCKETS).size)
        assertEquals(0, database.rows(ITEMS).size)
    }

    @Test
    fun pruningAndPuttingDeleteOnlyExpiredBucketsWithTheirItems() = runTest {
        val otherKey = key.copy(radiusMeters = 400)
        val newestKey = key.copy(radiusMeters = 200)
        val fresh = bucket.copy(key = otherKey, fetchedAtEpochMillis = 20_000L, items = listOf(stop))
        apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
        apiCache.putBucket(fresh, minFetchedAtEpochMillis = 0L, maxBuckets = 25)

        apiCache.pruneExpired(minFetchedAtEpochMillis = 20_000L)

        assertEquals(listOf(otherKey.storageKey), database.rows(BUCKETS).map { it["bucketKey"] })
        assertEquals(listOf(otherKey.storageKey), database.rows(ITEMS).map { it["bucketKey"] })

        apiCache.putBucket(emptyBucket(newestKey, 30_000L), minFetchedAtEpochMillis = 20_001L, maxBuckets = 25)

        assertEquals(listOf(newestKey.storageKey), database.rows(BUCKETS).map { it["bucketKey"] })
        assertEquals(0, database.rows(ITEMS).size)
    }

    @Test
    fun lruTrimEvictsLeastRecentlyAccessedBucket() = runTest {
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
    fun evictingAnExpiredBucketNeverRemovesOneThatIsPutAtTheSameTime() = runTest {
        val fresh = bucket.copy(fetchedAtEpochMillis = 50_000L)
        repeat(50) {
            apiCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)

            val read = launch { apiCache.getBucket(key, minFetchedAtEpochMillis = 20_000L, 60_000L) }
            val write = launch { apiCache.putBucket(fresh, minFetchedAtEpochMillis = 0L, maxBuckets = 25) }
            read.join()
            write.join()

            assertEquals(fresh, apiCache.getBucket(key, minFetchedAtEpochMillis = 20_000L, 70_000L))
        }
    }

    private suspend fun lastAccessedAt(): String? = database.rows(BUCKETS).single()["lastAccessedAtEpochMillis"]

    private fun emptyBucket(key: NearbyTransitCacheKey, fetchedAt: Long) = CachedNearbyTransitBucket(
        key = key,
        fetchedAtEpochMillis = fetchedAt,
        items = emptyList(),
    )

    private companion object {
        const val BUCKETS = "nearby_transit_cache_buckets"
        const val ITEMS = "nearby_transit_cache_items"
    }
}
