package com.proj.hslnav.core.database.internal

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        JourneyEntity::class,
        JourneyVisitedStopEntity::class,
        JourneyPathPointEntity::class,
        ModeCatalogLocationEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
internal abstract class HslNavDatabase : RoomDatabase() {
    abstract fun journeyDao(): JourneyDao

    abstract fun modeCatalogDao(): ModeCatalogDao
}
