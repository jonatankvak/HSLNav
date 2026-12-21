@file:OptIn(com.apollographql.apollo.annotations.ApolloExperimental::class)

package com.proj.hslnav.core.network.nearby

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.network.NetworkTransport
import com.apollographql.apollo.testing.MapTestNetworkTransport
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import com.apollographql.apollo.testing.registerTestResponse
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.digitransit.cache.Cache.cache
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class ApolloNearbyTransitRemoteSourceTest {
    @Test
    fun cacheKeepsQueryArgumentsIsolated() = runTest {
        val client = testClient()
        val firstOperation = NearbyTransitQuery(60.17, 24.94, 500)
        val secondOperation = NearbyTransitQuery(60.18, 24.95, 900)
        client.enqueueTestResponse(firstOperation, responseData("HSL:first"))
        client.enqueueTestResponse(secondOperation, responseData("HSL:second"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals("HSL:first", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        assertEquals("HSL:second", remoteSource.getNearbyTransit(60.18, 24.95, 900).items.single().location.id)
        assertEquals("HSL:first", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        assertEquals("HSL:second", remoteSource.getNearbyTransit(60.18, 24.95, 900).items.single().location.id)
    }

    @Test
    fun sharedEntityDoesNotMixQueryRelativeDistance() = runTest {
        val client = testClient()
        val firstOperation = NearbyTransitQuery(60.17, 24.94, 500)
        val secondOperation = NearbyTransitQuery(60.18, 24.95, 900)
        client.enqueueTestResponse(firstOperation, responseData("HSL:shared", distance = 80))
        client.enqueueTestResponse(secondOperation, responseData("HSL:shared", distance = 260))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals(80, remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().walkingDistanceMeters)
        assertEquals(260, remoteSource.getNearbyTransit(60.18, 24.95, 900).items.single().walkingDistanceMeters)
        assertEquals(80, remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().walkingDistanceMeters)
    }

    @Test
    fun emptySuccessIsCached() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        val empty = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius("stopAtDistanceConnection", emptyList()),
        )
        client.enqueueTestResponse(operation, empty)
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals(emptyList<NetworkNearbyTransitItem>(), remoteSource.getNearbyTransit(60.17, 24.94, 500).items)
        assertEquals(emptyList<NetworkNearbyTransitItem>(), remoteSource.getNearbyTransit(60.17, 24.94, 500).items)
    }

    @Test
    fun forceRefreshBypassesFreshCache() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, responseData("HSL:old"))
        client.enqueueTestResponse(operation, responseData("HSL:new"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals("HSL:old", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        assertEquals(
            "HSL:new",
            remoteSource.getNearbyTransit(60.17, 24.94, 500, forceRefresh = true).items.single().location.id,
        )
    }

    @Test
    fun failedRefreshLeavesPreviouslyAcceptedCacheEntry() = runTest {
        val transport = QueueTestNetworkTransport()
        val client = ApolloClient.Builder()
            .networkTransport(transport)
            .cache(MemoryCacheFactory())
            .build()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, responseData("HSL:cached"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")
        remoteSource.getNearbyTransit(60.17, 24.94, 500)
        transport.enqueueNetworkError()

        runCatching {
            remoteSource.getNearbyTransit(60.17, 24.94, 500, forceRefresh = true)
        }.onSuccess { throw AssertionError("Refresh was expected to fail") }

        assertEquals(
            "HSL:cached",
            remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id,
        )
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingKeyFailsBeforeNetworkExecution() = runTest {
        ApolloNearbyTransitRemoteSource(testClient(), "")
            .getNearbyTransit(60.17, 24.94, 500)
    }

    @Test
    fun expiredMemoryEntryFallsThroughToNetwork() = runTest {
        val client = testClient(expireAfterMillis = 1)
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, responseData("HSL:old"))
        client.enqueueTestResponse(operation, responseData("HSL:fresh"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals("HSL:old", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        delay(10)
        assertEquals("HSL:fresh", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
    }

    @Test
    fun evictedEntryFallsThroughToNetwork() = runTest {
        val client = testClient(maxSizeBytes = 1)
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, responseData("HSL:first"))
        client.enqueueTestResponse(operation, responseData("HSL:second"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals("HSL:first", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        assertEquals("HSL:second", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
    }

    @Test
    fun mixedQualityResponseIsReturnedButNotCached() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, mixedResponseData("HSL:valid"))
        client.enqueueTestResponse(operation, responseData("HSL:replacement"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        assertEquals("HSL:valid", remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id)
        assertEquals(
            "HSL:replacement",
            remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id,
        )
    }

    @Test
    fun concurrentDifferentQueriesRemainIndependent() = runTest {
        val transport = MapTestNetworkTransport()
        val firstOperation = NearbyTransitQuery(60.17, 24.94, 500)
        val secondOperation = NearbyTransitQuery(60.18, 24.95, 900)
        val client = ApolloClient.Builder()
            .networkTransport(transport)
            .cache(MemoryCacheFactory(maxSizeBytes = 256 * 1024))
            .build()
        client.registerTestResponse(firstOperation, responseData("HSL:first"))
        client.registerTestResponse(secondOperation, responseData("HSL:second"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val ids = coroutineScope {
            listOf(
                async { remoteSource.getNearbyTransit(60.17, 24.94, 500).items.single().location.id },
                async { remoteSource.getNearbyTransit(60.18, 24.95, 900).items.single().location.id },
            ).awaitAll()
        }

        assertEquals(setOf("HSL:first", "HSL:second"), ids.toSet())
    }

    @Test
    fun cancellationPropagatesThroughNetworkBoundary() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(SuspendingNetworkTransport())
            .cache(MemoryCacheFactory())
            .build()
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val job = launch { remoteSource.getNearbyTransit(60.17, 24.94, 500) }
        yield()
        job.cancelAndJoin()

        assertEquals(true, job.isCancelled)
    }
}

private fun testClient(
    maxSizeBytes: Int = 256 * 1024,
    expireAfterMillis: Long = -1,
): ApolloClient = ApolloClient.Builder()
    .networkTransport(QueueTestNetworkTransport())
    .cache(
        MemoryCacheFactory(
            maxSizeBytes = maxSizeBytes,
            expireAfterMillis = expireAfterMillis,
        ),
    )
    .build()

private fun responseData(id: String, distance: Int = 100) = NearbyTransitQuery.Data(
    NearbyTransitQuery.StopsByRadius(
        __typename = "stopAtDistanceConnection",
        edges = listOf(
            NearbyTransitQuery.Edge(
                __typename = "stopAtDistanceEdge",
                node = NearbyTransitQuery.Node(
                    __typename = "stopAtDistance",
                    distance = distance,
                    stop = NearbyTransitQuery.Stop(
                        __typename = "Stop",
                        gtfsId = id,
                        name = id,
                        lat = 60.17,
                        lon = 24.94,
                        locationType = LocationType.STOP,
                        routes = listOf(NearbyTransitQuery.Route("Route", TransitMode.BUS)),
                        parentStation = null,
                    ),
                ),
            ),
        ),
    ),
)

private fun mixedResponseData(id: String): NearbyTransitQuery.Data {
    val validEdge = responseData(id).stopsByRadius!!.edges!!.single()
    return NearbyTransitQuery.Data(
        NearbyTransitQuery.StopsByRadius(
            __typename = "stopAtDistanceConnection",
            edges = listOf(validEdge, NearbyTransitQuery.Edge("stopAtDistanceEdge", node = null)),
        ),
    )
}

private class SuspendingNetworkTransport : NetworkTransport {
    override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> = flow {
        awaitCancellation()
    }

    override fun dispose() = Unit
}
