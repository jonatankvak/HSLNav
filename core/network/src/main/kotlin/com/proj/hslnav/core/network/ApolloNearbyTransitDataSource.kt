package com.proj.hslnav.core.network

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.apolloStore
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.isFromCache
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

class ApolloNearbyTransitDataSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : NearbyTransitDataSource {
    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): NetworkNearbyTransitData {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
        require(radiusMeters in 1..5_000) { "Radius must be between 1 and 5000 metres." }

        val operation = NearbyTransitQuery(latitude, longitude, radiusMeters)
        val call = apolloClient.query(operation).doNotStore(true)
        val response = try {
            if (forceRefresh) call.fetchPolicy(FetchPolicy.NetworkOnly).execute() else call.execute()
        } catch (error: ApolloException) {
            throw error.toNetworkFailure()
        }

        response.exception?.let { throw it.toNetworkFailure() }
        if (response.hasErrors()) {
            throw NetworkFailure.GraphQl(response.errors.orEmpty().map { it.message })
        }

        val mappedResponse = response.data?.mapNetworkNearbyTransitData()
            ?: throw NetworkFailure.InvalidPayload("data")

        if (!response.isFromCache && mappedResponse.cacheable) {
            try {
                apolloClient.apolloStore.writeOperation(operation, response.data!!, response.errors)
            } catch (_: ApolloException) {
                // A best-effort cache write must not discard a valid network response.
            }
        }

        return mappedResponse.data
    }
}

internal data class MappedNearbyTransitResponse(
    val data: NetworkNearbyTransitData,
    val cacheable: Boolean,
)

internal fun NearbyTransitQuery.Data.toNetworkNearbyTransitData(): NetworkNearbyTransitData =
    mapNetworkNearbyTransitData().data

internal fun NearbyTransitQuery.Data.mapNetworkNearbyTransitData(): MappedNearbyTransitResponse {
    val connection = stopsByRadius ?: throw NetworkFailure.InvalidPayload("data.stopsByRadius")
    val edges = connection.edges ?: throw NetworkFailure.InvalidPayload("data.stopsByRadius.edges")
    var rejectedItem = false
    val items = edges.mapIndexedNotNull { index, edge ->
        try {
            val node = edge?.node
                ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node")
            val stop = node.stop
                ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.stop")
            val distance = node.distance
                ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.distance")
            if (distance < 0) {
                throw NetworkFailure.InvalidPayload(
                    "stopsByRadius.edges[$index].node.distance",
                )
            }

            NetworkNearbyTransitItem(
                location = stop.toNetworkLocation(index),
                walkingDistanceMeters = distance,
                parentStation = stop.parentStation?.toNetworkLocation(index),
            )
        } catch (_: NetworkFailure.InvalidPayload) {
            rejectedItem = true
            null
        }
    }
    if (edges.isNotEmpty() && items.isEmpty()) {
        throw NetworkFailure.InvalidPayload("data.stopsByRadius.edges")
    }

    return MappedNearbyTransitResponse(
        data = NetworkNearbyTransitData(items = items.mergeDuplicateLocations()),
        cacheable = !rejectedItem,
    )
}

private fun List<NetworkNearbyTransitItem>.mergeDuplicateLocations(): List<NetworkNearbyTransitItem> =
    groupBy { it.location.id }
        .map { (_, group) ->
            val nearest = group.minBy { it.walkingDistanceMeters }
            nearest.copy(
                location = nearest.location.copy(
                    modes = group.flatMapTo(linkedSetOf()) { it.location.modes },
                ),
                parentStation = group.mapNotNull { it.parentStation }.firstOrNull()?.let { parent ->
                    parent.copy(
                        modes = group.mapNotNull { it.parentStation }
                            .flatMapTo(linkedSetOf()) { it.modes },
                    )
                },
            )
        }
        .sortedBy { it.walkingDistanceMeters }

private fun NearbyTransitQuery.Stop.toNetworkLocation(index: Int): NetworkTransitLocation =
    NetworkTransitLocation(
        id = gtfsId.requireNotBlank("stopsByRadius.edges[$index].node.stop.gtfsId"),
        name = name.requireNotBlank("stopsByRadius.edges[$index].node.stop.name"),
        latitude = lat ?: throw NetworkFailure.InvalidPayload(
            "stopsByRadius.edges[$index].node.stop.lat",
        ),
        longitude = lon ?: throw NetworkFailure.InvalidPayload(
            "stopsByRadius.edges[$index].node.stop.lon",
        ),
        kind = locationType.toNetworkKind(),
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
    )

private fun NearbyTransitQuery.ParentStation.toNetworkLocation(index: Int): NetworkTransitLocation =
    NetworkTransitLocation(
        id = gtfsId.requireNotBlank("stopsByRadius.edges[$index].node.stop.parentStation.gtfsId"),
        name = name.requireNotBlank("stopsByRadius.edges[$index].node.stop.parentStation.name"),
        latitude = lat ?: throw NetworkFailure.InvalidPayload(
            "stopsByRadius.edges[$index].node.stop.parentStation.lat",
        ),
        longitude = lon ?: throw NetworkFailure.InvalidPayload(
            "stopsByRadius.edges[$index].node.stop.parentStation.lon",
        ),
        kind = NetworkTransitLocationKind.STATION,
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
    )

private fun LocationType?.toNetworkKind(): NetworkTransitLocationKind = when (this) {
    LocationType.STOP -> NetworkTransitLocationKind.STOP
    LocationType.STATION -> NetworkTransitLocationKind.STATION
    else -> throw NetworkFailure.InvalidPayload("stop.locationType")
}

private fun String.requireNotBlank(field: String): String =
    takeUnless(String::isBlank) ?: throw NetworkFailure.InvalidPayload(field)

private fun TransitMode?.toNetworkMode(): NetworkTransitMode = when (this) {
    TransitMode.BUS -> NetworkTransitMode.BUS
    TransitMode.TRAM -> NetworkTransitMode.TRAM
    TransitMode.SUBWAY -> NetworkTransitMode.SUBWAY
    TransitMode.RAIL -> NetworkTransitMode.RAIL
    TransitMode.FERRY -> NetworkTransitMode.FERRY
    else -> NetworkTransitMode.OTHER
}

internal fun ApolloException.toNetworkFailure(now: Instant = Instant.now()): NetworkFailure =
    if (this is ApolloHttpException) {
        NetworkFailure.Http(
            statusCode = statusCode,
            retryAfterSeconds = headers
                .firstOrNull { it.name.equals("Retry-After", ignoreCase = true) }
                ?.value
                ?.parseRetryAfterSeconds(now),
            cause = this,
        )
    } else {
        NetworkFailure.Transport(this)
    }

internal fun String.parseRetryAfterSeconds(now: Instant): Long? =
    trim().toLongOrNull()?.takeIf { it >= 0 }
        ?: runCatching {
            Duration.between(
                now,
                ZonedDateTime.parse(trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(),
            ).seconds.coerceAtLeast(0)
        }.getOrNull()
