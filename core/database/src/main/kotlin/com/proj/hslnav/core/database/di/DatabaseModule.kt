package com.proj.hslnav.core.database.di

import com.proj.hslnav.core.database.cache.ModeCatalogApiCache
import com.proj.hslnav.core.database.cache.NearbyTransitApiCache
import com.proj.hslnav.core.database.cache.RoomModeCatalogApiCache
import com.proj.hslnav.core.database.cache.RoomNearbyTransitApiCache
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.journey.RoomJourneyDurableStore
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
    abstract fun bindJourneyDurableStore(
        implementation: RoomJourneyDurableStore,
    ): JourneyDurableStore

    @Binds
    @Singleton
    abstract fun bindModeCatalogApiCache(
        implementation: RoomModeCatalogApiCache,
    ): ModeCatalogApiCache

    @Binds
    @Singleton
    abstract fun bindNearbyTransitApiCache(
        implementation: RoomNearbyTransitApiCache,
    ): NearbyTransitApiCache
}
