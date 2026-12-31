package com.helstop.core.data.di

import com.helstop.core.data.attribution.DataAttributionRepository
import com.helstop.core.data.attribution.DefaultDataAttributionRepository
import com.helstop.core.data.catalog.DefaultModeStopCatalogRepository
import com.helstop.core.data.catalog.ModeStopCatalogRepository
import com.helstop.core.data.nearby.DefaultNearbyTransitRepository
import com.helstop.core.data.nearby.NearbyTransitRepository
import com.helstop.core.data.ongoing.DefaultOngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.progression.DefaultProgressionRepository
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.data.territory.DefaultTerritoryRepository
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.data.vehicles.DefaultLiveVehicleRepository
import com.helstop.core.data.vehicles.LiveVehicleRepository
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
    abstract fun bindTerritoryRepository(
        implementation: DefaultTerritoryRepository,
    ): TerritoryRepository

    @Binds
    @Singleton
    internal abstract fun bindModeStopCatalogRepository(
        implementation: DefaultModeStopCatalogRepository,
    ): ModeStopCatalogRepository

    @Binds
    @Singleton
    abstract fun bindProgressionRepository(
        implementation: DefaultProgressionRepository,
    ): ProgressionRepository

    @Binds
    @Singleton
    abstract fun bindLiveVehicleRepository(
        implementation: DefaultLiveVehicleRepository,
    ): LiveVehicleRepository

    @Binds
    @Singleton
    internal abstract fun bindOngoingJourneyRepository(
        implementation: DefaultOngoingJourneyRepository,
    ): OngoingJourneyRepository

    @Binds
    @Singleton
    abstract fun bindDataAttributionRepository(
        implementation: DefaultDataAttributionRepository,
    ): DataAttributionRepository
}
