package com.proj.hslnav.core.database.internal

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.junit.Assert.assertEquals
import org.junit.Test

class Migration4To5Test {
    private val before = exportedTables(version = 4)
    private val after = exportedTables(version = 5)

    @Test
    fun onlyTheNearbyTransitItemsChange() {
        assertEquals(before - ITEMS, after - ITEMS)
        assertEquals(after.getValue(ITEMS), Migration4To5.statements.filter { it.startsWith("CREATE") })
    }

    @Test
    fun clearsTheNearbyTransitCacheAndKeepsJourneys() {
        BundledSQLiteDriver().open(":memory:").use { db ->
            before.values.flatten().forEach(db::execSQL)
            db.execSQL("INSERT INTO journeys VALUES ('kept', 'Journey', 'LIVE_GPS', 1000, 2000)")
            db.execSQL("INSERT INTO $BUCKETS VALUES ('601700:249380:800', 601700, 249380, 800, 1000, 1000)")
            db.execSQL(
                "INSERT INTO $ITEMS VALUES (1, '601700:249380:800', 0, 'HSL:platform', 'Platform', 60.17, 24.94, " +
                    "'STOP', 'METRO', 90, 'HSL:station', 'Station', 60.17, 24.94, 'METRO')",
            )

            Migration4To5.statements.forEach(db::execSQL)

            assertEquals(1, db.count("journeys"))
            assertEquals(0, db.count(ITEMS))
            // A bucket left without its items would be a cached "no stops nearby".
            assertEquals(0, db.count(BUCKETS))
            assertEquals(emptyList<String>(), db.columns(ITEMS).filter { it.startsWith("parentStation") })
        }
    }

    private fun SQLiteConnection.count(table: String): Int = prepare("SELECT COUNT(*) FROM $table").use {
        it.step()
        it.getInt(0)
    }

    private fun SQLiteConnection.columns(table: String): List<String> =
        prepare("SELECT * FROM $table").use { it.getColumnNames() }

    private companion object {
        const val BUCKETS = "nearby_transit_cache_buckets"
        const val ITEMS = "nearby_transit_cache_items"
    }
}
