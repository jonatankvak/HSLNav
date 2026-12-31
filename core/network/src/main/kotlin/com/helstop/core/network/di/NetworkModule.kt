package com.helstop.core.network.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.DefaultHttpEngine
import com.helstop.core.common.coroutines.ApplicationScope
import com.helstop.core.common.coroutines.IoDispatcher
import com.helstop.core.network.catalog.ApolloModeStopCatalogRemoteSource
import com.helstop.core.network.catalog.ModeStopCatalogRemoteSource
import com.helstop.core.network.nearby.ApolloNearbyTransitRemoteSource
import com.helstop.core.network.nearby.NearbyTransitRemoteSource
import com.helstop.core.network.vehicles.ApolloVehicleTripRemoteSource
import com.helstop.core.network.vehicles.LiveVehicleRemoteSource
import com.helstop.core.network.vehicles.MqttLiveVehicleRemoteSource
import com.helstop.core.network.vehicles.VehicleTripRemoteSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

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
    abstract fun bindVehicleTripRemoteSource(
        implementation: ApolloVehicleTripRemoteSource,
    ): VehicleTripRemoteSource
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val Endpoint = "https://api.digitransit.fi/routing/v2/hsl/gtfs/v1"
    private const val LiveVehicleBroker = "ssl://mqtt.hsl.fi:8883"

    @Provides
    @Singleton
    fun provideApolloClient(
        @DigitransitApiKey apiKey: String,
    ): ApolloClient = ApolloClient.Builder()
        .httpServerUrl(Endpoint)
        .addHttpHeader("digitransit-subscription-key", apiKey)
        .httpEngine(DefaultHttpEngine(timeoutMillis = 15_000))
        .build()

    @Provides
    @Singleton
    fun provideLiveVehicleRemoteSource(
        @ApplicationScope applicationScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): LiveVehicleRemoteSource = MqttLiveVehicleRemoteSource(
        brokerUri = LiveVehicleBroker,
        cleanupScope = applicationScope,
        ioDispatcher = ioDispatcher,
    )
}
