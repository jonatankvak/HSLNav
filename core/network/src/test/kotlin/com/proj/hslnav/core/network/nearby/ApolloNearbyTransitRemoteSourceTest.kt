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
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApolloNearbyTransitRemoteSourceTest {
    @Test
    fun executesStatelessRequestsDirectlyAgainstNetwork() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, responseData("HSL:first"))
        client.enqueueTestResponse(operation, responseData("HSL:second"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val first = remoteSource.getNearbyTransit(60.17, 24.94, 500)
        val second = remoteSource.getNearbyTransit(60.17, 24.94, 500)

        assertEquals("HSL:first", first.items.single().location.id)
        assertTrue(first.cacheable)
        assertEquals("HSL:second", second.items.single().location.id)
        assertTrue(second.cacheable)
    }

    @Test
    fun returnsEmptySuccessAsCacheable() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        val empty = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(emptyList()),
        )
        client.enqueueTestResponse(operation, empty)
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val result = remoteSource.getNearbyTransit(60.17, 24.94, 500)

        assertEquals(emptyList<NearbyTransitItem>(), result.items)
        assertTrue(result.cacheable)
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingKeyFailsBeforeNetworkExecution() = runTest {
        ApolloNearbyTransitRemoteSource(testClient(), "")
            .getNearbyTransit(60.17, 24.94, 500)
    }

    @Test
    fun mixedQualityResponseIsReturnedAndFlaggedNonCacheable() = runTest {
        val client = testClient()
        val operation = NearbyTransitQuery(60.17, 24.94, 500)
        client.enqueueTestResponse(operation, mixedResponseData("HSL:valid"))
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val result = remoteSource.getNearbyTransit(60.17, 24.94, 500)

        assertEquals("HSL:valid", result.items.single().location.id)
        assertFalse(result.cacheable)
    }

    @Test
    fun concurrentDifferentQueriesRemainIndependent() = runTest {
        val transport = MapTestNetworkTransport()
        val firstOperation = NearbyTransitQuery(60.17, 24.94, 500)
        val secondOperation = NearbyTransitQuery(60.18, 24.95, 900)
        val client = ApolloClient.Builder()
            .networkTransport(transport)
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
            .build()
        val remoteSource = ApolloNearbyTransitRemoteSource(client, "test-key")

        val job = launch { remoteSource.getNearbyTransit(60.17, 24.94, 500) }
        yield()
        job.cancelAndJoin()

        assertEquals(true, job.isCancelled)
    }
}

private fun testClient(): ApolloClient = ApolloClient.Builder()
    .networkTransport(QueueTestNetworkTransport())
    .build()

private fun responseData(id: String, distance: Int = 100) = NearbyTransitQuery.Data(
    NearbyTransitQuery.StopsByRadius(
        edges = listOf(
            NearbyTransitQuery.Edge(
                node = NearbyTransitQuery.Node(
                    distance = distance,
                    stop = NearbyTransitQuery.Stop(
                        gtfsId = id,
                        name = id,
                        lat = 60.17,
                        lon = 24.94,
                        locationType = LocationType.STOP,
                        routes = listOf(NearbyTransitQuery.Route(TransitMode.BUS)),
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
            edges = listOf(validEdge, NearbyTransitQuery.Edge(node = null)),
        ),
    )
}

private class SuspendingNetworkTransport : NetworkTransport {
    override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> = flow {
        awaitCancellation()
    }

    override fun dispose() = Unit
}
