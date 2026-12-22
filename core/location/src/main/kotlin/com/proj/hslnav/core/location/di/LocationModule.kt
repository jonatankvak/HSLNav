package com.proj.hslnav.core.location.di

import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.internal.AndroidLocationAccessMonitor
import com.proj.hslnav.core.location.internal.DefaultLocationRepository
import com.proj.hslnav.core.location.internal.FusedLocationClient
import com.proj.hslnav.core.location.internal.LocationAccessMonitor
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
    abstract fun bindLocationAccessMonitor(
        implementation: AndroidLocationAccessMonitor,
    ): LocationAccessMonitor

    @Binds
    abstract fun bindLocationClient(
        implementation: FusedLocationClient,
    ): LocationClient
}
