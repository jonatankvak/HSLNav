package com.helstop.core.location.di

import com.helstop.core.location.FakeLocationOverride
import com.helstop.core.location.internal.FusedLocationClient
import com.helstop.core.location.internal.LocationClient
import com.helstop.core.location.internal.MockLocationPolicy
import com.helstop.core.location.internal.OverridableLocationClient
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
