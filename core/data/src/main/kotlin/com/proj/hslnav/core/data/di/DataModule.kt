package com.proj.hslnav.core.data.di

import com.proj.hslnav.core.data.attribution.DataAttributionRepository
import com.proj.hslnav.core.data.attribution.DefaultDataAttributionRepository
import com.proj.hslnav.core.data.catalog.DefaultModeStopCatalogRepository
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.DefaultJourneyRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.nearby.DefaultNearbyTransitRepository
import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.data.ongoing.DefaultOngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.progression.DefaultProgressionRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.recording.DefaultFieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.territory.DefaultTerritoryRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.data.vehicles.DefaultLiveVehicleRepository
import com.proj.hslnav.core.data.vehicles.LiveVehicleRepository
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
        implementation: DefaultTerritoryRepository,
    ): TerritoryRepository

    @Binds
    @Singleton
    abstract fun bindModeStopCatalogRepository(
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

    @Binds
    @Singleton
    internal abstract fun bindFieldRecorder(
        implementation: DefaultFieldRecorder,
    ): FieldRecorder
}
