package com.proj.hslnav.core.database.internal

import androidx.room.Database
import androidx.room.RoomDatabase
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheEntity
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity

@Database(
    entities = [
        JourneyEntity::class,
        JourneyVisitedStopEntity::class,
        JourneyPathPointEntity::class,
        ModeCatalogCacheEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
internal abstract class HslNavRoomDatabase : RoomDatabase() {
    abstract fun journeyDao(): JourneyDao

    abstract fun modeCatalogCacheDao(): ModeCatalogCacheDao
}
