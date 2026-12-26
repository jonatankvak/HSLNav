package com.proj.hslnav.core.database.internal

import androidx.room.Database
import androidx.room.RoomDatabase
import com.proj.hslnav.core.database.cache.internal.ApiCacheMetadataDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheBucketEntity
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheItemEntity
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyEntity
import com.proj.hslnav.core.database.journey.internal.JourneyPathPointEntity
import com.proj.hslnav.core.database.journey.internal.JourneyVisitedStopEntity

@Database(
    entities = [
        JourneyEntity::class,
        JourneyVisitedStopEntity::class,
        JourneyPathPointEntity::class,
        ModeStopCatalogCacheEntity::class,
        NearbyTransitCacheBucketEntity::class,
        NearbyTransitCacheItemEntity::class,
    ],
    version = HslNavRoomDatabase.VERSION,
    exportSchema = true,
)
internal abstract class HslNavRoomDatabase : RoomDatabase() {
    abstract fun journeyDao(): JourneyDao

    abstract fun modeStopCatalogCacheDao(): ModeStopCatalogCacheDao

    abstract fun nearbyTransitCacheDao(): NearbyTransitCacheDao

    abstract fun apiCacheMetadataDao(): ApiCacheMetadataDao

    companion object {
        const val VERSION = 3
    }
}
