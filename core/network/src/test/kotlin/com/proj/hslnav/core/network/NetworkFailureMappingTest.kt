package com.proj.hslnav.core.network

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloRequest
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.http.HttpHeader
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.exception.ApolloNetworkException
import com.apollographql.apollo.network.NetworkTransport
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NetworkFailureMappingTest {
    private val now = Instant.parse("2026-09-11T12:00:00Z")

    @Test
    fun mapsApolloHttpExceptionWithRetryAfterDeltaSeconds() {
        val exception = ApolloHttpException(
            statusCode = 429,
            headers = listOf(HttpHeader("Retry-After", "90")),
            body = null,
            message = "Too Many Requests",
        )

        val mapped = exception.toNetworkFailure(now) as NetworkFailure.Http

        assertEquals(429, mapped.statusCode)
        assertEquals(90L, mapped.retryAfterSeconds)
        assertSame(exception, mapped.cause)
    }

    @Test
    fun mapsApolloHttpExceptionWithCaseInsensitiveRetryAfterHttpDate() {
        val exception = ApolloHttpException(
            statusCode = 503,
            headers = listOf(HttpHeader("retry-after", "Fri, 11 Sep 2026 12:02:30 GMT")),
            body = null,
            message = "Service Unavailable",
        )

        val mapped = exception.toNetworkFailure(now) as NetworkFailure.Http

        assertEquals(503, mapped.statusCode)
        assertEquals(150L, mapped.retryAfterSeconds)
    }

    @Test
    fun mapsApolloHttpExceptionWithoutRetryAfterHeader() {
        val exception = ApolloHttpException(
            statusCode = 401,
            headers = listOf(HttpHeader("Content-Type", "application/json")),
            body = null,
            message = "Unauthorized",
        )

        val mapped = exception.toNetworkFailure(now) as NetworkFailure.Http

        assertEquals(401, mapped.statusCode)
        assertNull(mapped.retryAfterSeconds)
    }

    @Test
    fun mapsNonHttpApolloExceptionToTransportFailure() {
        val exception = ApolloNetworkException("timeout")

        val mapped = exception.toNetworkFailure(now)

        assertTrue(mapped is NetworkFailure.Transport)
        assertSame(exception, mapped.cause)
    }

    @Test
    fun queryDataMapsResponseHttpException() = runTest {
        val httpException = ApolloHttpException(
            statusCode = 429,
            headers = listOf(HttpHeader("RETRY-AFTER", "30")),
            body = null,
            message = "Rate limited",
        )
        val client = clientReturning { request ->
            ApolloResponse.Builder(request.operation, request.requestUuid)
                .exception(httpException)
                .build()
        }

        try {
            client.queryData(NearbyTransitQuery(60.17, 24.94, 500))
            fail("Expected NetworkFailure.Http")
        } catch (error: NetworkFailure.Http) {
            assertEquals(429, error.statusCode)
            assertEquals(30L, error.retryAfterSeconds)
        }
    }

    @Test
    fun queryDataMapsThrownApolloNetworkExceptionToTransport() = runTest {
        val client = ApolloClient.Builder()
            .networkTransport(
                object : NetworkTransport {
                    override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> =
                        flow { throw ApolloNetworkException("no route to host") }

                    override fun dispose() = Unit
                },
            )
            .build()

        try {
            client.queryData(NearbyTransitQuery(60.17, 24.94, 500))
            fail("Expected NetworkFailure.Transport")
        } catch (error: NetworkFailure.Transport) {
            assertTrue(error.cause is ApolloNetworkException)
        }
    }

    @Test
    fun queryDataMapsGraphQlErrorsEvenWhenPartialDataPresent() = runTest {
        val partialData = NearbyTransitQuery.Data(NearbyTransitQuery.StopsByRadius(emptyList()))
        val client = clientReturning { request ->
            ApolloResponse.Builder(request.operation, request.requestUuid)
                .data(partialData)
                .errors(
                    listOf(
                        Error.Builder(message = "Field failed").build(),
                    ),
                )
                .build()
        }

        try {
            client.queryData(NearbyTransitQuery(60.17, 24.94, 500))
            fail("Expected NetworkFailure.GraphQl")
        } catch (error: NetworkFailure.GraphQl) {
            assertEquals(listOf("Field failed"), error.messages)
        }
    }

    @Test
    fun queryDataMapsNullDataWithoutErrorsOrExceptionToInvalidPayload() = runTest {
        val client = clientReturning { request ->
            ApolloResponse.Builder(request.operation, request.requestUuid)
                .build()
        }

        try {
            client.queryData(NearbyTransitQuery(60.17, 24.94, 500))
            fail("Expected NetworkFailure.InvalidPayload")
        } catch (error: NetworkFailure.InvalidPayload) {
            assertEquals("data", error.field)
        }
    }

    private fun clientReturning(
        builder: (ApolloRequest<NearbyTransitQuery.Data>) -> ApolloResponse<NearbyTransitQuery.Data>,
    ): ApolloClient = ApolloClient.Builder()
        .networkTransport(
            object : NetworkTransport {
                override fun <D : Operation.Data> execute(request: ApolloRequest<D>): Flow<ApolloResponse<D>> {
                    @Suppress("UNCHECKED_CAST")
                    val response = builder(request as ApolloRequest<NearbyTransitQuery.Data>) as ApolloResponse<D>
                    return flowOf(response)
                }

                override fun dispose() = Unit
            },
        )
        .build()
}
