package com.proj.hslnav.core.database

import android.content.ContextWrapper
import androidx.room.Room
import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.proj.hslnav.core.database.cache.ApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.database.cache.NearbyTransitApiCache
import com.proj.hslnav.core.database.cache.RoomApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.RoomModeStopCatalogApiCache
import com.proj.hslnav.core.database.cache.RoomNearbyTransitApiCache
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.journey.RoomJourneyDurableStore
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.RoomOngoingJourneyStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.rules.ExternalResource

/**
 * The real stores and caches on one Room database in memory, with the SQLite that comes with
 * `BundledSQLiteDriver`. Room itself stays hidden, so other modules can use this in their JVM tests.
 *
 * @param queryDispatcher where Room runs its queries. With [Dispatchers.Unconfined] nothing is left
 * running in the background, so tests with virtual time can rely on `runCurrent()`.
 */
class InMemoryDatabaseRule(
    queryDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ExternalResource(), AutoCloseable {
    // Room needs a context, but an in-memory database with its own driver takes nothing from it.
    private val room = Room.inMemoryDatabaseBuilder(ContextWrapper(null), HslNavRoomDatabase::class.java)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(queryDispatcher)
        .build()

    val journeys: JourneyDurableStore = RoomJourneyDurableStore(room.journeyDao())
    val ongoingJourney: OngoingJourneyStore =
        RoomOngoingJourneyStore(room.ongoingJourneyDao(), room.ongoingJourneyLogDao())
    val modeStopCatalogs: ModeStopCatalogApiCache = RoomModeStopCatalogApiCache(room.modeStopCatalogCacheDao())
    val nearbyTransit: NearbyTransitApiCache = RoomNearbyTransitApiCache(room.nearbyTransitCacheDao())
    val apiCacheMetadata: ApiCacheMetadataStore = RoomApiCacheMetadataStore(room.apiCacheMetadataDao())

    override fun after() = close()

    /** Only for a database that is not a `@Rule`. */
    override fun close() = room.close()

    /** For what a store cannot do itself, such as saving what another app version would have saved. */
    suspend fun execute(sql: String) = room.useWriterConnection { it.execSQL(sql) }

    /** Makes every later insert into [table] fail with an `SQLException`. */
    suspend fun failInsertsInto(table: String) = failEvery("INSERT ON", table)

    /** Makes every later update of a row in [table] fail with an `SQLException`. */
    suspend fun failUpdatesOf(table: String) = failEvery("UPDATE ON", table)

    /** Makes every later deletion of a row in [table] fail with an `SQLException`. */
    suspend fun failDeletesFrom(table: String) = failEvery("DELETE ON", table)

    /** The rows as they are saved: the text of each column by its name, without `rowId`. */
    suspend fun rows(table: String): List<Map<String, String?>> = room.useReaderConnection { connection ->
        connection.usePrepared("SELECT * FROM $table") { statement ->
            buildList {
                while (statement.step()) {
                    val columns = statement.getColumnNames().withIndex().filter { it.value != "rowId" }
                    add(
                        columns.associate { (i, name) ->
                            name to if (statement.isNull(i)) null else statement.getText(i)
                        },
                    )
                }
            }
        }
    }

    private suspend fun failEvery(change: String, table: String) {
        val trigger = "fail_${change.substringBefore(' ')}_$table"
        execute("CREATE TRIGGER $trigger BEFORE $change $table BEGIN SELECT RAISE(ABORT, 'full'); END")
    }
}
