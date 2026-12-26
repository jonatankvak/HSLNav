package com.proj.hslnav.core.database.internal

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Adds the rides of accepted **Journeys** and the **Ongoing Journey**. Existing tables stay as they are. */
internal object Migration3To4 : Migration(3, 4) {
    /** The same statements as in the exported schema `4.json`. */
    val statements: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `journey_rides` (`rowId` INTEGER PRIMARY KEY AUTOINCREMENT NOT " +
            "NULL, `journeyId` TEXT NOT NULL, `sequenceIndex` INTEGER NOT NULL, `mode` TEXT, `routeId` " +
            "TEXT, `routeName` TEXT, `directionId` INTEGER, `tripId` TEXT, `serviceDate` TEXT, " +
            "`boardingStopId` TEXT NOT NULL, `boardedAtEpochMillis` INTEGER NOT NULL, `exitStopId` TEXT " +
            "NOT NULL, `exitedAtEpochMillis` INTEGER NOT NULL, FOREIGN KEY(`journeyId`) REFERENCES " +
            "`journeys`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_journey_rides_journeyId` ON `journey_rides` (`journeyId`)",
        "CREATE TABLE IF NOT EXISTS `ongoing_journeys` (`id` TEXT NOT NULL, `startedAtEpochMillis` " +
            "INTEGER NOT NULL, `finishedAtEpochMillis` INTEGER, `outcome` TEXT, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `ongoing_journey_fixes` (`rowId` INTEGER PRIMARY KEY " +
            "AUTOINCREMENT NOT NULL, `journeyId` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` " +
            "REAL NOT NULL, `accuracyMeters` REAL NOT NULL, `atEpochMillis` INTEGER NOT NULL, `isFake` " +
            "INTEGER NOT NULL, FOREIGN KEY(`journeyId`) REFERENCES `ongoing_journeys`(`id`) ON UPDATE NO " +
            "ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_ongoing_journey_fixes_journeyId` ON " +
            "`ongoing_journey_fixes` (`journeyId`)",
        "CREATE TABLE IF NOT EXISTS `ongoing_journey_sightings` (`rowId` INTEGER PRIMARY KEY " +
            "AUTOINCREMENT NOT NULL, `journeyId` TEXT NOT NULL, `operatorId` INTEGER NOT NULL, " +
            "`vehicleNumber` INTEGER NOT NULL, `mode` TEXT NOT NULL, `routeId` TEXT NOT NULL, " +
            "`routeName` TEXT NOT NULL, `directionId` INTEGER NOT NULL, `latitude` REAL NOT NULL, " +
            "`longitude` REAL NOT NULL, `positionSource` TEXT NOT NULL, `atEpochMillis` INTEGER NOT " +
            "NULL, `currentStopId` TEXT, `nextStopId` TEXT, `tripId` TEXT, `serviceDate` TEXT, FOREIGN " +
            "KEY(`journeyId`) REFERENCES `ongoing_journeys`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_ongoing_journey_sightings_journeyId` ON " +
            "`ongoing_journey_sightings` (`journeyId`)",
        "CREATE TABLE IF NOT EXISTS `ongoing_journey_trips` (`journeyId` TEXT NOT NULL, `tripId` " +
            "TEXT NOT NULL, `serviceDate` TEXT NOT NULL, `stops` TEXT NOT NULL, PRIMARY KEY(`journeyId`, " +
            "`tripId`, `serviceDate`), FOREIGN KEY(`journeyId`) REFERENCES `ongoing_journeys`(`id`) ON " +
            "UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE TABLE IF NOT EXISTS `ongoing_journey_offline_periods` (`rowId` INTEGER PRIMARY KEY " +
            "AUTOINCREMENT NOT NULL, `journeyId` TEXT NOT NULL, `startedAtEpochMillis` INTEGER NOT NULL, " +
            "`endedAtEpochMillis` INTEGER, FOREIGN KEY(`journeyId`) REFERENCES `ongoing_journeys`(`id`) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_ongoing_journey_offline_periods_journeyId` ON " +
            "`ongoing_journey_offline_periods` (`journeyId`)",
        "CREATE TABLE IF NOT EXISTS `ongoing_journey_answers` (`rowId` INTEGER PRIMARY KEY " +
            "AUTOINCREMENT NOT NULL, `journeyId` TEXT NOT NULL, `rideStartedAtEpochMillis` INTEGER NOT " +
            "NULL, `offeredVehiclesCsv` TEXT NOT NULL, `chosenVehicle` TEXT, FOREIGN KEY(`journeyId`) " +
            "REFERENCES `ongoing_journeys`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_ongoing_journey_answers_journeyId` ON " +
            "`ongoing_journey_answers` (`journeyId`)",
    )

    override fun migrate(db: SupportSQLiteDatabase) = statements.forEach(db::execSQL)
}
