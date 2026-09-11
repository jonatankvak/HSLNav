package com.proj.hslnav.core.data

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NearbyTransitDataSource
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkNearbyTransitData
import com.proj.hslnav.core.network.NetworkNearbyTransitItem
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNearbyTransitRepositoryTest {
    @Test
    fun mapsNetworkModelsToDomainModels() = runTest {
        val repository = DefaultNearbyTransitRepository(
            FakeDataSource(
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
        )

        val item = repository.getNearbyTransit(60.17, 24.94, 800).getOrThrow().items.single()

        assertEquals("HSL:1000001", item.location.id)
        assertEquals(TransitLocationKind.STATION, item.location.kind)
        assertEquals(setOf(TransitMode.TRAIN, TransitMode.METRO), item.location.modes)
        assertEquals(140, item.walkingDistanceMeters)
    }

    @Test
    fun mapsTransportFailureWithoutExposingNetworkTypes() = runTest {
        val repository = DefaultNearbyTransitRepository(
            object : NearbyTransitDataSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw NetworkFailure.Transport(IllegalStateException())
            },
        )

        assertTrue(repository.getNearbyTransit(60.17, 24.94, 800).exceptionOrNull() is NearbyTransitFailure.Connection)
    }

    @Test
    fun preservesRateLimitRetryDelay() = runTest {
        val repository = DefaultNearbyTransitRepository(
            object : NearbyTransitDataSource {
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
        )

        val error = repository.getNearbyTransit(60.17, 24.94, 800).exceptionOrNull()
            as NearbyTransitFailure.RateLimited
        assertEquals(45L, error.retryAfterSeconds)
    }

    @Test
    fun rejectsInvalidInputBeforeCallingNetwork() = runTest {
        val dataSource = FakeDataSource(NetworkNearbyTransitData(emptyList()))
        val result = DefaultNearbyTransitRepository(dataSource)
            .getNearbyTransit(Double.NaN, 24.94, 800)

        assertTrue(result.exceptionOrNull() is NearbyTransitFailure.InvalidQuery)
        assertFalse(dataSource.wasCalled)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotWrappedInResult() = runTest {
        DefaultNearbyTransitRepository(
            object : NearbyTransitDataSource {
                override suspend fun getNearbyTransit(
                    latitude: Double,
                    longitude: Double,
                    radiusMeters: Int,
                    forceRefresh: Boolean,
                ): NetworkNearbyTransitData = throw CancellationException()
            },
        ).getNearbyTransit(60.17, 24.94, 800)
    }
}

private class FakeDataSource(
    private val data: NetworkNearbyTransitData,
) : NearbyTransitDataSource {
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
