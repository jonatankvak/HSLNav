package com.helstop.core.database.di

import com.helstop.core.database.HelStopDatabaseProvider
import com.helstop.core.database.cache.internal.ApiCacheMetadataDao
import com.helstop.core.database.cache.internal.ModeStopCatalogCacheDao
import com.helstop.core.database.cache.internal.NearbyTransitCacheDao
import com.helstop.core.database.journey.internal.JourneyDao
import com.helstop.core.database.ongoing.internal.OngoingJourneyDao
import com.helstop.core.database.ongoing.internal.OngoingJourneyLogDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object DaoModule {
    @Provides
    fun provideJourneyDao(database: HelStopDatabaseProvider): JourneyDao = database.journeyDao()

    @Provides
    fun provideOngoingJourneyDao(database: HelStopDatabaseProvider): OngoingJourneyDao = database.ongoingJourneyDao()

    @Provides
    fun provideOngoingJourneyLogDao(
        database: HelStopDatabaseProvider,
    ): OngoingJourneyLogDao = database.ongoingJourneyLogDao()

    @Provides
    fun provideModeStopCatalogCacheDao(
        database: HelStopDatabaseProvider,
    ): ModeStopCatalogCacheDao = database.modeStopCatalogCacheDao()

    @Provides
    fun provideNearbyTransitCacheDao(
        database: HelStopDatabaseProvider,
    ): NearbyTransitCacheDao = database.nearbyTransitCacheDao()

    @Provides
    fun provideApiCacheMetadataDao(
        database: HelStopDatabaseProvider,
    ): ApiCacheMetadataDao = database.apiCacheMetadataDao()
}
