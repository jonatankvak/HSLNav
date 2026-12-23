package com.proj.hslnav.core.location.di

import com.proj.hslnav.core.location.internal.FusedLocationClient
import com.proj.hslnav.core.location.internal.LocationClient
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LocationClientModule {
    @Binds
    abstract fun bindLocationClient(
        implementation: FusedLocationClient,
    ): LocationClient
}
