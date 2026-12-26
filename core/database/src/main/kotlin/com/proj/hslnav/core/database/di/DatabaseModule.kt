package com.proj.hslnav.core.database.di

import com.proj.hslnav.core.database.cache.ApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.ModeStopCatalogApiCache
import com.proj.hslnav.core.database.cache.NearbyTransitApiCache
import com.proj.hslnav.core.database.cache.RoomApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.RoomModeStopCatalogApiCache
import com.proj.hslnav.core.database.cache.RoomNearbyTransitApiCache
import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.database.journey.RoomJourneyDurableStore
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.RoomOngoingJourneyStore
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
    abstract fun bindOngoingJourneyStore(
        implementation: RoomOngoingJourneyStore,
    ): OngoingJourneyStore

    @Binds
    @Singleton
    abstract fun bindModeStopCatalogApiCache(
        implementation: RoomModeStopCatalogApiCache,
    ): ModeStopCatalogApiCache

    @Binds
    @Singleton
    abstract fun bindNearbyTransitApiCache(
        implementation: RoomNearbyTransitApiCache,
    ): NearbyTransitApiCache

    @Binds
    @Singleton
    abstract fun bindApiCacheMetadataStore(
        implementation: RoomApiCacheMetadataStore,
    ): ApiCacheMetadataStore
}
