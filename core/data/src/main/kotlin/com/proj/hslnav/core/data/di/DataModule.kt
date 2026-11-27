package com.proj.hslnav.core.data.di

import com.proj.hslnav.core.data.DefaultNearbyTransitRepository
import com.proj.hslnav.core.data.NearbyTransitRepository
import com.proj.hslnav.core.data.catalog.DefaultModeCatalogRepository
import com.proj.hslnav.core.data.catalog.ModeCatalogRepository
import com.proj.hslnav.core.data.journey.DefaultJourneyRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.territory.BundledTerritoryRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindNearbyTransitRepository(
        implementation: DefaultNearbyTransitRepository,
    ): NearbyTransitRepository

    @Binds
    @Singleton
    abstract fun bindJourneyRepository(
        implementation: DefaultJourneyRepository,
    ): JourneyRepository

    @Binds
    @Singleton
    abstract fun bindTerritoryRepository(
        implementation: BundledTerritoryRepository,
    ): TerritoryRepository

    @Binds
    @Singleton
    abstract fun bindModeCatalogRepository(
        implementation: DefaultModeCatalogRepository,
    ): ModeCatalogRepository

    @Binds
    @Singleton
    abstract fun bindProgressionRepository(
        implementation: DefaultProgressionRepository,
    ): ProgressionRepository
}
