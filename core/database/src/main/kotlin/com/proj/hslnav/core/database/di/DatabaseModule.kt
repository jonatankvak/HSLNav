package com.proj.hslnav.core.database.di

import com.proj.hslnav.core.database.JourneyLocalDataSource
import com.proj.hslnav.core.database.ModeCatalogLocalDataSource
import com.proj.hslnav.core.database.RoomJourneyLocalDataSource
import com.proj.hslnav.core.database.RoomModeCatalogLocalDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseModule {
    @Binds
    @Singleton
    abstract fun bindJourneyLocalDataSource(
        implementation: RoomJourneyLocalDataSource,
    ): JourneyLocalDataSource

    @Binds
    @Singleton
    abstract fun bindModeCatalogLocalDataSource(
        implementation: RoomModeCatalogLocalDataSource,
    ): ModeCatalogLocalDataSource
}
