package com.proj.hslnav.core.network.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.DefaultHttpEngine
import com.proj.hslnav.core.network.catalog.ApolloModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.catalog.ModeStopCatalogRemoteSource
import com.proj.hslnav.core.network.nearby.ApolloNearbyTransitRemoteSource
import com.proj.hslnav.core.network.nearby.NearbyTransitRemoteSource
import com.proj.hslnav.core.network.vehicles.ApolloVehicleTripRemoteSource
import com.proj.hslnav.core.network.vehicles.LiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.MqttLiveVehicleRemoteSource
import com.proj.hslnav.core.network.vehicles.VehicleTripRemoteSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkBindings {
    @Binds
    abstract fun bindNearbyTransitRemoteSource(
        implementation: ApolloNearbyTransitRemoteSource,
    ): NearbyTransitRemoteSource

    @Binds
    abstract fun bindModeStopCatalogRemoteSource(
        implementation: ApolloModeStopCatalogRemoteSource,
    ): ModeStopCatalogRemoteSource

    @Binds
    @Singleton
    abstract fun bindLiveVehicleRemoteSource(
        implementation: MqttLiveVehicleRemoteSource,
    ): LiveVehicleRemoteSource

    @Binds
    abstract fun bindVehicleTripRemoteSource(
        implementation: ApolloVehicleTripRemoteSource,
    ): VehicleTripRemoteSource
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val Endpoint = "https://api.digitransit.fi/routing/v2/hsl/gtfs/v1"

    @Provides
    @Singleton
    fun provideApolloClient(
        @DigitransitApiKey apiKey: String,
    ): ApolloClient = ApolloClient.Builder()
        .httpServerUrl(Endpoint)
        .addHttpHeader("digitransit-subscription-key", apiKey)
        .httpEngine(DefaultHttpEngine(timeoutMillis = 15_000))
        .build()
}
