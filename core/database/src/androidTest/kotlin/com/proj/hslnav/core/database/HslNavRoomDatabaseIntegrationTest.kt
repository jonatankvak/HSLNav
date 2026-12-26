package com.proj.hslnav.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheItemEntity
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HslNavRoomDatabaseIntegrationTest {
    private lateinit var database: HslNavRoomDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HslNavRoomDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun journeyInsertAtomicAndDuplicatePrimaryKeyAbortsWithoutOrphans() = runTest {
        val dao = database.journeyDao()
        val firstJourney = journeyEntity(id = "j-1", startedAt = 2_000L, finishedAt = 3_000L)
        val earlierJourney = journeyEntity(id = "j-0", startedAt = 1_000L, finishedAt = 1_500L)

        dao.insertJourneyWithDetails(
            journey = firstJourney,
            stops = listOf(stopEntity(journeyId = "j-1", sequenceIndex = 0, stopId = "HSL:1040601")),
            pathPoints = listOf(pathPointEntity(journeyId = "j-1", sequenceIndex = 0, recordedAt = 2_000L)),
        )
        dao.insertJourneyWithDetails(
            journey = earlierJourney,
            stops = listOf(stopEntity(journeyId = "j-0", sequenceIndex = 0, stopId = "HSL:1020601")),
            pathPoints = listOf(pathPointEntity(journeyId = "j-0", sequenceIndex = 0, recordedAt = 1_000L)),
        )

        val ordered = dao.getJourneys()
        assertEquals(listOf("j-0", "j-1"), ordered.map { it.journey.id })
        assertEquals(1, dao.getJourneyById("j-1")?.visitedStops?.size)
        assertEquals(1, dao.getJourneyById("j-1")?.pathPoints?.size)

        // Duplicate primary key must ABORT and roll back child inserts
        try {
            dao.insertJourneyWithDetails(
                journey = firstJourney.copy(title = "Duplicate"),
                stops = listOf(stopEntity(journeyId = "j-1", sequenceIndex = 1, stopId = "HSL:999")),
                pathPoints = listOf(pathPointEntity(journeyId = "j-1", sequenceIndex = 1, recordedAt = 4_000L)),
            )
            fail("Expected SQLiteConstraintException on duplicate journey ID")
        } catch (_: SQLiteConstraintException) {
            // Expected ABORT behavior
        }

        val afterConflict = dao.getJourneyById("j-1")
        assertEquals("Journey j-1", afterConflict?.journey?.title)
        assertEquals(2, tableRowCount("journeys"))
        assertEquals(2, tableRowCount("journey_visited_stops"))
        assertEquals(2, tableRowCount("journey_path_points"))
    }

    @Test
    fun journeyInsertRollsBackParentWhenChildInsertFailsForeignKey() = runTest {
        val dao = database.journeyDao()

        try {
            dao.insertJourneyWithDetails(
                journey = journeyEntity(id = "j-rollback", startedAt = 1_000L, finishedAt = 2_000L),
                stops = listOf(
                    stopEntity(journeyId = "j-rollback", sequenceIndex = 0, stopId = "HSL:valid-child"),
                    stopEntity(journeyId = "missing-parent", sequenceIndex = 1, stopId = "HSL:bad-fk"),
                ),
                pathPoints = listOf(pathPointEntity(journeyId = "j-rollback", sequenceIndex = 0, recordedAt = 1_000L)),
            )
            fail("Expected SQLiteConstraintException on foreign key violation during child insert")
        } catch (_: SQLiteConstraintException) {
            // Expected @Transaction rollback after parent row was inserted
        }

        assertNull(dao.getJourneyById("j-rollback"))
        assertEquals(0, tableRowCount("journeys"))
        assertEquals(0, tableRowCount("journey_visited_stops"))
        assertEquals(0, tableRowCount("journey_path_points"))
    }

    @Test
    fun deleteAllJourneysCascadesToStopsAndPathPoints() = runTest {
        val dao = database.journeyDao()
        dao.insertJourneyWithDetails(
            journey = journeyEntity(id = "j-1", startedAt = 1_000L, finishedAt = 2_000L),
            stops = listOf(
                stopEntity(journeyId = "j-1", sequenceIndex = 0, stopId = "HSL:1"),
                stopEntity(journeyId = "j-1", sequenceIndex = 1, stopId = "HSL:2"),
            ),
            pathPoints = listOf(
                pathPointEntity(journeyId = "j-1", sequenceIndex = 0, recordedAt = 1_000L),
                pathPointEntity(journeyId = "j-1", sequenceIndex = 1, recordedAt = 2_000L),
            ),
        )
        assertEquals(1, tableRowCount("journeys"))
        assertEquals(2, tableRowCount("journey_visited_stops"))
        assertEquals(2, tableRowCount("journey_path_points"))

        dao.deleteAllJourneys()

        assertEquals(0, tableRowCount("journeys"))
        assertEquals(0, tableRowCount("journey_visited_stops"))
        assertEquals(0, tableRowCount("journey_path_points"))
    }

    @Test
    fun nearbyCacheReplaceAndPruneHandlesReplacementExpirationLruAndCascade() = runTest {
        val dao = database.nearbyTransitCacheDao()

        dao.replaceAndPrune(
            bucket = bucketEntity(key = "expired", fetchedAt = 500L, accessedAt = 500L),
            items = listOf(cacheItemEntity(bucketKey = "expired", sequenceIndex = 0, locationId = "HSL:exp")),
            minFetchedAtEpochMillis = 0L,
            maxBuckets = 10,
        )
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "bucket-a", fetchedAt = 2_000L, accessedAt = 2_000L),
            items = listOf(
                cacheItemEntity(bucketKey = "bucket-a", sequenceIndex = 0, locationId = "HSL:a1"),
                cacheItemEntity(bucketKey = "bucket-a", sequenceIndex = 1, locationId = "HSL:a2"),
            ),
            minFetchedAtEpochMillis = 1_000L,
            maxBuckets = 10,
        )
        // Expired bucket and its child item must have been pruned via CASCADE
        assertNull(dao.getBucketWithItems("expired"))
        assertEquals(1, tableRowCount("nearby_transit_cache_buckets"))
        assertEquals(2, tableRowCount("nearby_transit_cache_items"))

        // Replace bucket-a with a single item — old items must be replaced via CASCADE
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "bucket-a", fetchedAt = 2_500L, accessedAt = 2_500L),
            items = listOf(cacheItemEntity(bucketKey = "bucket-a", sequenceIndex = 0, locationId = "HSL:a-new")),
            minFetchedAtEpochMillis = 1_000L,
            maxBuckets = 2,
        )
        assertEquals(
            listOf("HSL:a-new"),
            dao.getBucketWithItems("bucket-a")?.items?.map(NearbyTransitCacheItemEntity::locationId),
        )
        assertEquals(1, tableRowCount("nearby_transit_cache_items"))

        // Add bucket-b, touch bucket-a so bucket-b becomes LRU, then insert bucket-c with maxBuckets = 2
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "bucket-b", fetchedAt = 3_000L, accessedAt = 3_000L),
            items = listOf(
                cacheItemEntity(bucketKey = "bucket-b", sequenceIndex = 0, locationId = "HSL:b1"),
                cacheItemEntity(bucketKey = "bucket-b", sequenceIndex = 1, locationId = "HSL:b2"),
            ),
            minFetchedAtEpochMillis = 1_000L,
            maxBuckets = 2,
        )
        dao.touchBucket(bucketKey = "bucket-a", accessedAtEpochMillis = 4_000L)
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "bucket-c", fetchedAt = 5_000L, accessedAt = 5_000L),
            items = listOf(cacheItemEntity(bucketKey = "bucket-c", sequenceIndex = 0, locationId = "HSL:c1")),
            minFetchedAtEpochMillis = 1_000L,
            maxBuckets = 2,
        )

        assertNotNull(dao.getBucketWithItems("bucket-a"))
        assertNull(dao.getBucketWithItems("bucket-b"))
        assertNotNull(dao.getBucketWithItems("bucket-c"))
        assertEquals(2, tableRowCount("nearby_transit_cache_buckets"))
        assertEquals(2, tableRowCount("nearby_transit_cache_items"))
    }

    @Test
    fun nearbyCacheDeleteExpiredAndConditionalDeleteRespectTimestampsAndCascade() = runTest {
        val dao = database.nearbyTransitCacheDao()
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "stale", fetchedAt = 1_000L, accessedAt = 1_000L),
            items = listOf(cacheItemEntity(bucketKey = "stale", sequenceIndex = 0, locationId = "HSL:stale")),
            minFetchedAtEpochMillis = 0L,
            maxBuckets = 10,
        )
        dao.replaceAndPrune(
            bucket = bucketEntity(key = "fresh", fetchedAt = 5_000L, accessedAt = 5_000L),
            items = listOf(cacheItemEntity(bucketKey = "fresh", sequenceIndex = 0, locationId = "HSL:fresh")),
            minFetchedAtEpochMillis = 0L,
            maxBuckets = 10,
        )

        // Conditional delete on a newer bucket must NOT delete it
        dao.deleteBucketIfExpired(bucketKey = "fresh", minFetchedAtEpochMillis = 3_000L)
        assertNotNull(dao.getBucketWithItems("fresh"))
        assertEquals(2, tableRowCount("nearby_transit_cache_buckets"))

        // Atomic getOrEvictExpiredBucket removes expired row and CASCADEs items
        assertNull(
            dao.getOrEvictExpiredBucket(
                bucketKey = "stale",
                minFetchedAtEpochMillis = 2_000L,
                accessedAtEpochMillis = 6_000L,
            ),
        )
        assertNull(dao.getBucketWithItems("stale"))
        assertEquals(1, tableRowCount("nearby_transit_cache_buckets"))
        assertEquals(1, tableRowCount("nearby_transit_cache_items"))

        // Atomic getOrEvictExpiredBucket touches valid row and returns it
        val hit = dao.getOrEvictExpiredBucket(
            bucketKey = "fresh",
            minFetchedAtEpochMillis = 2_000L,
            accessedAtEpochMillis = 7_500L,
        )
        assertEquals("fresh", hit?.bucket?.bucketKey)
        assertEquals(7_500L, dao.getBucketWithItems("fresh")?.bucket?.lastAccessedAtEpochMillis)

        // deleteExpiredBuckets removes all expired buckets and CASCADEs their items
        dao.deleteExpiredBuckets(minFetchedAtEpochMillis = 6_000L)
        assertEquals(0, tableRowCount("nearby_transit_cache_buckets"))
        assertEquals(0, tableRowCount("nearby_transit_cache_items"))
    }

    @Test
    fun modeStopCatalogReplaceIsAtomicAndSortedByModeNameAndLocationId() = runTest {
        val dao = database.modeStopCatalogCacheDao()
        dao.replaceCatalog(
            trackedMode = "METRO",
            entries = listOf(
                catalogEntity(mode = "METRO", id = "HSL:2", name = "Sörnäinen"),
                catalogEntity(mode = "METRO", id = "HSL:1", name = "Kamppi"),
            ),
        )
        dao.replaceCatalog(
            trackedMode = "FERRY",
            entries = listOf(
                catalogEntity(mode = "FERRY", id = "HSL:f2", name = "Kauppatori"),
                catalogEntity(mode = "FERRY", id = "HSL:f1", name = "Kauppatori"),
            ),
        )

        // Replace METRO atomically; FERRY must remain untouched
        dao.replaceCatalog(
            trackedMode = "METRO",
            entries = listOf(
                catalogEntity(mode = "METRO", id = "HSL:1000103", name = "Rautatientori"),
                catalogEntity(mode = "METRO", id = "HSL:1000102", name = "Kamppi"),
                catalogEntity(mode = "METRO", id = "HSL:1000101", name = "Kamppi"),
            ),
        )

        val metro = dao.getCatalogLocations("METRO")
        assertEquals(listOf("HSL:1000101", "HSL:1000102", "HSL:1000103"), metro.map { it.locationId })

        val allObserved = dao.observeAllCatalogLocations().first()
        assertEquals(
            listOf("FERRY:HSL:f1", "FERRY:HSL:f2", "METRO:HSL:1000101", "METRO:HSL:1000102", "METRO:HSL:1000103"),
            allObserved.map { "${it.trackedMode}:${it.locationId}" },
        )
    }

    @Test
    fun cacheClearsNeverAffectDurableJourneys() = runTest {
        val journeyDao = database.journeyDao()
        val nearbyDao = database.nearbyTransitCacheDao()
        val catalogDao = database.modeStopCatalogCacheDao()

        journeyDao.insertJourneyWithDetails(
            journey = journeyEntity(id = "durable-1", startedAt = 1_000L, finishedAt = 2_000L),
            stops = listOf(stopEntity(journeyId = "durable-1", sequenceIndex = 0, stopId = "HSL:1040601")),
            pathPoints = listOf(pathPointEntity(journeyId = "durable-1", sequenceIndex = 0, recordedAt = 1_000L)),
        )
        nearbyDao.replaceAndPrune(
            bucket = bucketEntity(key = "b-1", fetchedAt = 1_000L, accessedAt = 1_000L),
            items = listOf(cacheItemEntity(bucketKey = "b-1", sequenceIndex = 0, locationId = "HSL:1")),
            minFetchedAtEpochMillis = 0L,
            maxBuckets = 10,
        )
        catalogDao.replaceCatalog(
            trackedMode = "METRO",
            entries = listOf(catalogEntity(mode = "METRO", id = "HSL:1000102", name = "Kamppi")),
        )

        nearbyDao.deleteExpiredBuckets(minFetchedAtEpochMillis = Long.MAX_VALUE)
        catalogDao.deleteCatalogLocations("METRO")

        assertEquals(0, tableRowCount("nearby_transit_cache_buckets"))
        assertEquals(0, tableRowCount("nearby_transit_cache_items"))
        assertEquals(0, tableRowCount("mode_stop_catalog_locations"))
        assertEquals(1, tableRowCount("journeys"))
        assertEquals(1, tableRowCount("journey_visited_stops"))
        assertEquals(1, tableRowCount("journey_path_points"))
        assertTrue(journeyDao.getJourneyById("durable-1") != null)
    }

    private fun tableRowCount(tableName: String): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $tableName").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun journeyEntity(id: String, startedAt: Long, finishedAt: Long) = JourneyEntity(
        id = id,
        title = "Journey $id",
        source = "SIMULATED",
        startedAtEpochMillis = startedAt,
        finishedAtEpochMillis = finishedAt,
    )

    private fun stopEntity(journeyId: String, sequenceIndex: Int, stopId: String) = JourneyVisitedStopEntity(
        journeyId = journeyId,
        sequenceIndex = sequenceIndex,
        stopId = stopId,
        stopName = "Stop $stopId",
        stopLatitude = 60.1689,
        stopLongitude = 24.9317,
        stopKind = "STOP",
        modesCsv = "METRO",
        visitedAtEpochMillis = 1_500L,
        parentStationId = "HSL:1000102",
        parentStationName = "Kamppi",
        parentStationLatitude = 60.1689,
        parentStationLongitude = 24.9317,
    )

    private fun pathPointEntity(journeyId: String, sequenceIndex: Int, recordedAt: Long) = JourneyPathPointEntity(
        journeyId = journeyId,
        sequenceIndex = sequenceIndex,
        latitude = 60.1689,
        longitude = 24.9317,
        recordedAtEpochMillis = recordedAt,
    )

    private fun bucketEntity(key: String, fetchedAt: Long, accessedAt: Long) = NearbyTransitCacheBucketEntity(
        bucketKey = key,
        bucketLatE4 = 601_700,
        bucketLonE4 = 249_380,
        radiusMeters = 800,
        fetchedAtEpochMillis = fetchedAt,
        lastAccessedAtEpochMillis = accessedAt,
    )

    private fun cacheItemEntity(bucketKey: String, sequenceIndex: Int, locationId: String) =
        NearbyTransitCacheItemEntity(
            bucketKey = bucketKey,
            sequenceIndex = sequenceIndex,
            locationId = locationId,
            name = "Stop $locationId",
            latitude = 60.17,
            longitude = 24.94,
            kind = "STOP",
            modesCsv = "TRAM",
            walkingDistanceMeters = 100,
            parentStationId = null,
            parentStationName = null,
            parentStationLatitude = null,
            parentStationLongitude = null,
            parentStationModesCsv = "",
        )

    private fun catalogEntity(mode: String, id: String, name: String) = ModeStopCatalogCacheEntity(
        trackedMode = mode,
        locationId = id,
        name = name,
        latitude = 60.17,
        longitude = 24.94,
        kind = "STATION",
        modesCsv = mode,
        updatedAtEpochMillis = 10_000L,
    )
}
