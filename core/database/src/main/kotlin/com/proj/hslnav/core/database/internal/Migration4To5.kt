package com.proj.hslnav.core.database.internal

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Nearby transit is cached after **Station Grouping**, so its items no longer have a parent **Station**.
 * This **API Cache** is disposable, so its content is dropped and loaded again. The **Durable Store** stays as it is.
 */
internal object Migration4To5 : Migration(4, 5) {
    val statements: List<String> = listOf(
        "DROP TABLE IF EXISTS `nearby_transit_cache_items`",
        // The same statements as in the exported schema `5.json`.
        "CREATE TABLE IF NOT EXISTS `nearby_transit_cache_items` (`rowId` INTEGER PRIMARY KEY " +
            "AUTOINCREMENT NOT NULL, `bucketKey` TEXT NOT NULL, `sequenceIndex` INTEGER NOT NULL, " +
            "`locationId` TEXT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` " +
            "REAL NOT NULL, `kind` TEXT NOT NULL, `modesCsv` TEXT NOT NULL, `walkingDistanceMeters` " +
            "INTEGER NOT NULL, FOREIGN KEY(`bucketKey`) REFERENCES " +
            "`nearby_transit_cache_buckets`(`bucketKey`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_nearby_transit_cache_items_bucketKey` ON " +
            "`nearby_transit_cache_items` (`bucketKey`)",
        // A bucket without its items would say that there are no stops nearby.
        "DELETE FROM `nearby_transit_cache_buckets`",
    )

    override fun migrate(db: SupportSQLiteDatabase) = statements.forEach(db::execSQL)
}
