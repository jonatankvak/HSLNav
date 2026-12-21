package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.nearby.NearbyTransitRemoteSource
import com.proj.hslnav.core.network.nearby.NetworkNearbyTransitData
import com.proj.hslnav.core.network.nearby.NetworkNearbyTransitItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNearbyTransitRepositoryTest {
    private val bundledAssetSource = BundledNearbyTransitAssetSource()

    @Test
    fun mapsNetworkModelsToDomainModels() = runTest {
        val repository = DefaultNearbyTransitRepository(
            FakeNearbyTransitRemoteSource(
                NetworkNearbyTransitData(
                    listOf(
                        NetworkNearbyTransitItem(
                            NetworkTransitLocation(
                                id = "HSL:1000001",
                                name = "Central",
                                latitude = 60.17,
                                longitude = 24.94,
                                kind = NetworkTransitLocationKind.STATION,
                                modes = setOf(NetworkTransitMode.RAIL, NetworkTransitMode.SUBWAY),
                            ),
                            walkingDistanceMeters = 140,
                        ),
                    ),
                ),
            ),
            bundledAssetSource,
        )

        val item = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow().items.single()

        assertEquals("HSL:1000001", item.location.id)
        assertEquals(TransitLocationKind.STATION, item.location.kind)
        assertEquals(setOf(TransitMode.TRAIN, TransitMode.METRO), item.location.modes)
        assertEquals(140, item.walkingDistanceMeters)
    }

    @Test
    fun fallsBackToOfflineHelsinkiDatasetWhenApiKeyIsBlank() = runTest {
        val repository = DefaultNearbyTransitRepository(
            object : NearbyTransitRemoteSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw NetworkFailure.Configuration()
            },
            bundledAssetSource,
        )

        val data = repository.getNearbyTransit(60.1699, 24.9384, 800).getOrThrow()

        assertTrue(data.isOfflineFallback)
        assertTrue(data.items.isNotEmpty())
        assertTrue(data.items.any { it.location.name == "Rautatientori" })
    }

    @Test
    fun mapsTransportFailureWithoutExposingNetworkTypes() = runTest {
        val repository = DefaultNearbyTransitRepository(
            object : NearbyTransitRemoteSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw NetworkFailure.Transport(IllegalStateException())
            },
            bundledAssetSource,
        )

        assertTrue(repository.getNearbyTransit(60.17, 24.94, 800).exceptionOrNull() is NearbyTransitFailure.Connection)
    }

    @Test
    fun preservesRateLimitRetryDelay() = runTest {
        val repository = DefaultNearbyTransitRepository(
            object : NearbyTransitRemoteSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw NetworkFailure.Http(
                    statusCode = 429,
                    retryAfterSeconds = 45,
                    cause = IllegalStateException(),
                )
            },
            bundledAssetSource,
        )

        val error = repository.getNearbyTransit(60.17, 24.94, 800).exceptionOrNull()
            as NearbyTransitFailure.RateLimited
        assertEquals(45L, error.retryAfterSeconds)
    }

    @Test
    fun rejectsInvalidInputBeforeCallingNetwork() = runTest {
        val remoteSource = FakeNearbyTransitRemoteSource(NetworkNearbyTransitData(emptyList()))
        val result = DefaultNearbyTransitRepository(remoteSource, bundledAssetSource)
            .getNearbyTransit(Double.NaN, 24.94, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.InvalidQuery)
        assertFalse(remoteSource.wasCalled)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotWrappedInResult() = runTest {
        DefaultNearbyTransitRepository(
            object : NearbyTransitRemoteSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw CancellationException()
            },
            bundledAssetSource,
        ).getNearbyTransit(60.17, 24.94, 800)
    }
}

private class FakeNearbyTransitRemoteSource(
    private val data: NetworkNearbyTransitData,
) : NearbyTransitRemoteSource {
    var wasCalled: Boolean = false

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): NetworkNearbyTransitData {
        wasCalled = true
        return data
    }
}
