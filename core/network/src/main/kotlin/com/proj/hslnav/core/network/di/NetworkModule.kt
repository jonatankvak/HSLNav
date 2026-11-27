package com.proj.hslnav.core.network.di

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.http.DefaultHttpEngine
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.proj.hslnav.core.network.ApolloModeCatalogDataSource
import com.proj.hslnav.core.network.ApolloNearbyTransitDataSource
import com.proj.hslnav.core.network.ModeCatalogDataSource
import com.proj.hslnav.core.network.NearbyTransitDataSource
import com.proj.hslnav.core.network.digitransit.cache.Cache.cache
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
    abstract fun bindNearbyTransitDataSource(
        implementation: ApolloNearbyTransitDataSource,
    ): NearbyTransitDataSource

    @Binds
    abstract fun bindModeCatalogDataSource(
        implementation: ApolloModeCatalogDataSource,
    ): ModeCatalogDataSource
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val Endpoint = "https://api.digitransit.fi/routing/v2/hsl/gtfs/v1"
    private const val CacheSizeBytes = 10 * 1024 * 1024

    @Provides
    @Singleton
    fun provideApolloClient(
        @DigitransitApiKey apiKey: String,
    ): ApolloClient = ApolloClient.Builder()
        .httpServerUrl(Endpoint)
        .addHttpHeader("digitransit-subscription-key", apiKey)
        .httpEngine(DefaultHttpEngine(timeoutMillis = 15_000))
        .cache(MemoryCacheFactory(maxSizeBytes = CacheSizeBytes))
        .build()
}
