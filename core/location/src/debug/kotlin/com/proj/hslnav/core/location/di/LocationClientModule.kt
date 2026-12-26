package com.proj.hslnav.core.location.di

import com.proj.hslnav.core.location.FakeLocationOverride
import com.proj.hslnav.core.location.internal.FusedLocationClient
import com.proj.hslnav.core.location.internal.LocationClient
import com.proj.hslnav.core.location.internal.MockLocationPolicy
import com.proj.hslnav.core.location.internal.OverridableLocationClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object LocationClientModule {
    @Provides
    fun provideLocationClient(
        fusedLocationClient: FusedLocationClient,
        fakeLocation: FakeLocationOverride,
    ): LocationClient = OverridableLocationClient(fusedLocationClient, fakeLocation)

    @Provides
    fun provideMockLocationPolicy(): MockLocationPolicy = MockLocationPolicy { true }
}
