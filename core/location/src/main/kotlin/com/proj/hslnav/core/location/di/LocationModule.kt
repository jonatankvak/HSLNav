package com.proj.hslnav.core.location.di

import android.content.Context
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.proj.hslnav.core.location.LocationRepository
import com.proj.hslnav.core.location.internal.AndroidLocationAccessChecker
import com.proj.hslnav.core.location.internal.DefaultLocationRepository
import com.proj.hslnav.core.location.internal.LocationAccessChecker
import com.proj.hslnav.core.location.internal.PlayServicesStatus
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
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

    companion object {
        @Provides
        fun provideFusedLocationProviderClient(@ApplicationContext context: Context): FusedLocationProviderClient =
            LocationServices.getFusedLocationProviderClient(context)

        @Provides
        fun providePlayServicesStatus(@ApplicationContext context: Context): PlayServicesStatus =
            PlayServicesStatus { GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) }
    }
}
