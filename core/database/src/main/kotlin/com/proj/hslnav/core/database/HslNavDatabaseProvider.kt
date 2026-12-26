package com.proj.hslnav.core.database

import android.content.Context
import androidx.room.Room
import com.proj.hslnav.core.database.cache.internal.ApiCacheMetadataDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.di.DatabaseAllowDestructiveMigration
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.internal.applyHslNavMigrationPolicy
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyLogDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HslNavDatabaseProvider @Inject constructor(
    @ApplicationContext context: Context,
    @DatabaseAllowDestructiveMigration allowDestructiveMigration: Boolean,
) {
    private val room: HslNavRoomDatabase = Room.databaseBuilder(
        context.applicationContext,
        HslNavRoomDatabase::class.java,
        DATABASE_NAME,
    )
        .applyHslNavMigrationPolicy(allowDestructiveMigration = allowDestructiveMigration)
        .build()

    internal fun journeyDao(): JourneyDao = room.journeyDao()

    internal fun ongoingJourneyDao(): OngoingJourneyDao = room.ongoingJourneyDao()

    internal fun ongoingJourneyLogDao(): OngoingJourneyLogDao = room.ongoingJourneyLogDao()

    internal fun modeStopCatalogCacheDao(): ModeStopCatalogCacheDao = room.modeStopCatalogCacheDao()

    internal fun nearbyTransitCacheDao(): NearbyTransitCacheDao = room.nearbyTransitCacheDao()

    internal fun apiCacheMetadataDao(): ApiCacheMetadataDao = room.apiCacheMetadataDao()

    private companion object {
        const val DATABASE_NAME = "hslnav.db"
    }
}
