package com.helstop.core.database

import android.content.Context
import androidx.room.Room
import com.helstop.core.database.cache.internal.ApiCacheMetadataDao
import com.helstop.core.database.cache.internal.ModeStopCatalogCacheDao
import com.helstop.core.database.cache.internal.NearbyTransitCacheDao
import com.helstop.core.database.di.DatabaseAllowDestructiveMigration
import com.helstop.core.database.internal.HelStopRoomDatabase
import com.helstop.core.database.internal.applyHelStopMigrationPolicy
import com.helstop.core.database.journey.internal.JourneyDao
import com.helstop.core.database.ongoing.internal.OngoingJourneyDao
import com.helstop.core.database.ongoing.internal.OngoingJourneyLogDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HelStopDatabaseProvider @Inject constructor(
    @ApplicationContext context: Context,
    @DatabaseAllowDestructiveMigration allowDestructiveMigration: Boolean,
) {
    private val room: HelStopRoomDatabase = Room.databaseBuilder(
        context.applicationContext,
        HelStopRoomDatabase::class.java,
        DATABASE_NAME,
    )
        .applyHelStopMigrationPolicy(allowDestructiveMigration = allowDestructiveMigration)
        .build()

    internal fun journeyDao(): JourneyDao = room.journeyDao()

    internal fun ongoingJourneyDao(): OngoingJourneyDao = room.ongoingJourneyDao()

    internal fun ongoingJourneyLogDao(): OngoingJourneyLogDao = room.ongoingJourneyLogDao()

    internal fun modeStopCatalogCacheDao(): ModeStopCatalogCacheDao = room.modeStopCatalogCacheDao()

    internal fun nearbyTransitCacheDao(): NearbyTransitCacheDao = room.nearbyTransitCacheDao()

    internal fun apiCacheMetadataDao(): ApiCacheMetadataDao = room.apiCacheMetadataDao()

    private companion object {
        const val DATABASE_NAME = "helstop.db"
    }
}
