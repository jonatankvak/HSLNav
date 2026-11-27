package com.proj.hslnav.core.data.di

import com.proj.hslnav.core.data.DefaultNearbyTransitRepository
import com.proj.hslnav.core.data.NearbyTransitRepository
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
}
