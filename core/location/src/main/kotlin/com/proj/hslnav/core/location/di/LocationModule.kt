package com.proj.hslnav.core.location.di

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.internal.AndroidLocationAccessChecker
import com.proj.hslnav.core.location.internal.DefaultLocationRepository
import com.proj.hslnav.core.location.internal.FusedLocationClient
import com.proj.hslnav.core.location.internal.LocationAccessChecker
import com.proj.hslnav.core.location.internal.LocationClient
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LocationModule {
    @Binds
    @Singleton
    abstract fun bindLocationRepository(
        implementation: DefaultLocationRepository,
    ): LocationRepository

    @Binds
    abstract fun bindLocationAccessChecker(
        implementation: AndroidLocationAccessChecker,
    ): LocationAccessChecker

    @Binds
    abstract fun bindLocationClient(
        implementation: FusedLocationClient,
    ): LocationClient
}
