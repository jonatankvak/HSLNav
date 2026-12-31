package com.proj.hslnav.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.proj.hslnav.core.database.cache.CachedNearbyTransitBucket
import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import com.proj.hslnav.core.database.cache.RoomNearbyTransitApiCache
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.internal.applyHslNavMigrationPolicy
import com.proj.hslnav.core.database.journey.RoomJourneyDurableStore
import com.proj.hslnav.core.database.ongoing.RoomOngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.JourneyRide
import com.proj.hslnav.core.model.JourneyRideVehicle
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val DATABASE_NAME = "migration-test.db"

@RunWith(AndroidJUnit4::class)
class HslNavDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun deleteDatabase() {
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun version3KeepsItsJourneysAndCanStoreRidesAndAnOngoingJourney() = runTest {
        createVersion(3) { db ->
            db.execSQL("INSERT INTO journeys VALUES ('old', 'Before rides', 'SIMULATED', 1000, 2000)")
            db.execSQL(
                "INSERT INTO journey_visited_stops VALUES " +
                    "(1, 'old', 0, 'HSL:1', 'Kamppi', 60.16, 24.93, 'STOP', 'METRO', 1500, NULL, NULL, NULL, NULL)",
            )
            db.execSQL("INSERT INTO journey_path_points VALUES (1, 'old', 0, 60.16, 24.93, 1000)")
        }

        val database = openCurrentVersion()
        try {
            val journeys = RoomJourneyDurableStore(database.journeyDao())
            val old = checkNotNull(journeys.getJourneyById("old"))
            assertEquals("Before rides", old.title)
            assertEquals(listOf("HSL:1"), old.visitedStops.map { it.stopId })
            assertEquals(1, old.path.size)
            assertEquals(emptyList<JourneyRide>(), old.rides)

            val ride = JourneyRide(
                vehicle = JourneyRideVehicle(
                    mode = TransitMode.TRAM,
                    routeId = "HSL:1004",
                    routeName = "4",
                    directionId = 1,
                    tripId = "HSL:1004_1",
                    serviceDate = LocalDate.of(2026, 12, 27),
                ),
                boardingStopId = "HSL:1",
                boardedAtEpochMillis = 3_000L,
                exitStopId = "HSL:2",
                exitedAtEpochMillis = 4_000L,
            )
            val new = old.copy(id = "new", rides = listOf(ride))
            journeys.saveAcceptedJourney(new)
            assertEquals(new, journeys.getJourneyById("new"))

            val ongoing = RoomOngoingJourneyStore(database.ongoingJourneyDao(), database.ongoingJourneyLogDao())
            assertNull(ongoing.load())
            ongoing.create("live", startedAtEpochMillis = 5_000L)
            assertEquals(SavedOngoingJourney("live", startedAtEpochMillis = 5_000L), ongoing.load())
        } finally {
            database.close()
        }
    }

    @Test
    fun version4KeepsItsJourneysAndLosesOnlyTheNearbyTransitCache() = runTest {
        val key = NearbyTransitCacheKey(bucketLatE4 = 601_700, bucketLonE4 = 249_380, radiusMeters = 800)
        createVersion(4) { db ->
            db.execSQL("INSERT INTO journeys VALUES ('old', 'Before grouping', 'LIVE_GPS', 1000, 2000)")
            db.execSQL(
                "INSERT INTO journey_visited_stops VALUES (1, 'old', 0, 'HSL:1', 'Kamppi 1', 60.16, 24.93, 'STOP', " +
                    "'METRO', 1500, 'HSL:10', 'Kamppi', 60.17, 24.94)",
            )
            db.execSQL("INSERT INTO ongoing_journeys VALUES ('live', 5000, NULL, NULL)")
            db.execSQL(
                "INSERT INTO mode_stop_catalog_locations VALUES " +
                    "('METRO', 'HSL:10', 'Kamppi', 60.17, 24.94, 'STATION', 'METRO', 1000)",
            )
            db.execSQL(
                "INSERT INTO nearby_transit_cache_buckets VALUES ('${key.storageKey}', 601700, 249380, 800, 1000, 1000)",
            )
            db.execSQL(
                "INSERT INTO nearby_transit_cache_items VALUES (1, '${key.storageKey}', 0, 'HSL:1', 'Kamppi 1', " +
                    "60.16, 24.93, 'STOP', 'METRO', 90, 'HSL:10', 'Kamppi', 60.17, 24.94, 'METRO')",
            )
        }

        val database = openCurrentVersion()
        try {
            val old = checkNotNull(RoomJourneyDurableStore(database.journeyDao()).getJourneyById("old"))
            assertEquals("HSL:10", old.visitedStops.single().parentStationId)
            val ongoing = RoomOngoingJourneyStore(database.ongoingJourneyDao(), database.ongoingJourneyLogDao())
            assertEquals(SavedOngoingJourney("live", startedAtEpochMillis = 5_000L), ongoing.load())
            assertEquals(1, database.modeStopCatalogCacheDao().getCatalogLocations("METRO").size)

            val nearbyCache = RoomNearbyTransitApiCache(database.nearbyTransitCacheDao())
            assertNull(nearbyCache.getBucket(key, minFetchedAtEpochMillis = 0L, accessedAtEpochMillis = 2_000L))
            val station = NearbyTransitItem(
                location = TransitLocation(
                    id = "HSL:10",
                    name = "Kamppi",
                    position = GeoPoint(60.17, 24.94),
                    kind = TransitLocationKind.STATION,
                    modes = setOf(TransitMode.METRO),
                ),
                walkingDistanceMeters = 90,
            )
            val bucket = CachedNearbyTransitBucket(key, fetchedAtEpochMillis = 3_000L, items = listOf(station))
            nearbyCache.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
            assertEquals(bucket, nearbyCache.getBucket(key, 0L, accessedAtEpochMillis = 4_000L))
        } finally {
            database.close()
        }
    }

    /** The release policy fails on a missing or wrong migration instead of dropping the tables. */
    private fun openCurrentVersion(): HslNavRoomDatabase =
        Room.databaseBuilder(context, HslNavRoomDatabase::class.java, DATABASE_NAME)
            .applyHslNavMigrationPolicy(allowDestructiveMigration = false)
            .build()

    private fun createVersion(version: Int, fill: (SQLiteDatabase) -> Unit) {
        val path = "${HslNavRoomDatabase::class.java.name}/$version.json"
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val schema = JSONObject(testContext.assets.open(path).bufferedReader().use { it.readText() })
            .getJSONObject("database")
        context.openOrCreateDatabase(DATABASE_NAME, Context.MODE_PRIVATE, null).use { db ->
            val entities = schema.getJSONArray("entities")
            repeat(entities.length()) { index ->
                val table = entities.getJSONObject(index)
                val name = table.getString("tableName")
                db.execSQL(table.getString("createSql").replace("\${TABLE_NAME}", name))
                val indices = table.optJSONArray("indices")
                repeat(indices?.length() ?: 0) { i ->
                    val sql = checkNotNull(indices).getJSONObject(i).getString("createSql")
                    db.execSQL(sql.replace("\${TABLE_NAME}", name))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { db.execSQL(setup.getString(it)) }
            db.version = version
            fill(db)
        }
    }
}
