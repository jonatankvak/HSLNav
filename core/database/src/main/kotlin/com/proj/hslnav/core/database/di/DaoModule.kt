package com.proj.hslnav.core.database.di

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.cache.internal.ApiCacheMetadataDao
import com.proj.hslnav.core.database.cache.internal.ModeStopCatalogCacheDao
import com.proj.hslnav.core.database.cache.internal.NearbyTransitCacheDao
import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyLogDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object DaoModule {
    @Provides
    fun provideJourneyDao(database: HslNavDatabaseProvider): JourneyDao = database.journeyDao()

    @Provides
    fun provideOngoingJourneyDao(database: HslNavDatabaseProvider): OngoingJourneyDao = database.ongoingJourneyDao()

    @Provides
    fun provideOngoingJourneyLogDao(
        database: HslNavDatabaseProvider,
    ): OngoingJourneyLogDao = database.ongoingJourneyLogDao()

    @Provides
    fun provideModeStopCatalogCacheDao(
        database: HslNavDatabaseProvider,
    ): ModeStopCatalogCacheDao = database.modeStopCatalogCacheDao()

    @Provides
    fun provideNearbyTransitCacheDao(
        database: HslNavDatabaseProvider,
    ): NearbyTransitCacheDao = database.nearbyTransitCacheDao()

    @Provides
    fun provideApiCacheMetadataDao(
        database: HslNavDatabaseProvider,
    ): ApiCacheMetadataDao = database.apiCacheMetadataDao()
}
