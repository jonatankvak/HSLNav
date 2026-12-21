package com.proj.hslnav.core.database

import android.content.Context
import androidx.room.Room
import com.proj.hslnav.core.database.cache.internal.ModeCatalogCacheDao
import com.proj.hslnav.core.database.internal.HslNavRoomDatabase
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HslNavDatabaseProvider @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val room: HslNavRoomDatabase = Room.databaseBuilder(
        context.applicationContext,
        HslNavRoomDatabase::class.java,
        DATABASE_NAME,
    ).build()

    internal fun journeyDao(): JourneyDao = room.journeyDao()

    internal fun modeCatalogCacheDao(): ModeCatalogCacheDao = room.modeCatalogCacheDao()

    private companion object {
        const val DATABASE_NAME = "hslnav.db"
    }
}
