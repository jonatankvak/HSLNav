package com.proj.hslnav.core.database

import android.content.Context
import androidx.room.Room
import com.proj.hslnav.core.database.internal.HslNavDatabase
import com.proj.hslnav.core.database.internal.JourneyDao
import com.proj.hslnav.core.database.internal.ModeCatalogDao
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HslNavLocalDatabase @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val room: HslNavDatabase = Room.databaseBuilder(
        context.applicationContext,
        HslNavDatabase::class.java,
        DATABASE_NAME,
    ).build()

    internal fun journeyDao(): JourneyDao = room.journeyDao()

    internal fun modeCatalogDao(): ModeCatalogDao = room.modeCatalogDao()

    private companion object {
        const val DATABASE_NAME = "hslnav.db"
    }
}
