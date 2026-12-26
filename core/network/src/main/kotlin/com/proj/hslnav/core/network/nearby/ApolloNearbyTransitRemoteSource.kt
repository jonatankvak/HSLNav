package com.proj.hslnav.core.network.nearby

import com.apollographql.apollo.ApolloClient
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.queryData
import com.proj.hslnav.core.network.toNetworkMode
import javax.inject.Inject

class ApolloNearbyTransitRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : NearbyTransitRemoteSource {
    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ): NetworkNearbyTransitData {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
        require(radiusMeters in 1..5_000) { "Radius must be between 1 and 5000 metres." }

        val operation = NearbyTransitQuery(latitude, longitude, radiusMeters)
        return apolloClient.queryData(operation).toNetworkNearbyTransitData()
    }
}

internal fun NearbyTransitQuery.Data.toNetworkNearbyTransitData(): NetworkNearbyTransitData {
    val connection = stopsByRadius ?: throw NetworkFailure.InvalidPayload("data.stopsByRadius")
    val edges = connection.edges ?: throw NetworkFailure.InvalidPayload("data.stopsByRadius.edges")
    var rejectedItem = false
    val items = edges.mapIndexedNotNull { index, edge ->
        try {
            edge.toNetworkNearbyTransitItem(index)
        } catch (_: NetworkFailure.InvalidPayload) {
            rejectedItem = true
            null
        }
    }
    if (edges.isNotEmpty() && items.isEmpty()) {
        throw NetworkFailure.InvalidPayload("data.stopsByRadius.edges")
    }

    return NetworkNearbyTransitData(
        items = items.mergeDuplicateLocations(),
        cacheable = !rejectedItem,
    )
}

private fun NearbyTransitQuery.Edge?.toNetworkNearbyTransitItem(index: Int): NetworkNearbyTransitItem {
    val node = this?.node
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node")
    val stop = node.stop
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.stop")
    val distance = node.distance
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.distance")
    if (distance < 0) {
        throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.distance")
    }

    return NetworkNearbyTransitItem(
        location = stop.toNetworkLocation(index),
        walkingDistanceMeters = distance,
        parentStation = stop.parentStation?.toNetworkLocation(index),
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
        latitude = lat.requireValidLatitude("stopsByRadius.edges[$index].node.stop.lat"),
        longitude = lon.requireValidLongitude("stopsByRadius.edges[$index].node.stop.lon"),
        kind = locationType.toNetworkKind(),
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
    )

private fun NearbyTransitQuery.ParentStation.toNetworkLocation(index: Int): NetworkTransitLocation =
    NetworkTransitLocation(
        id = gtfsId.requireNotBlank("stopsByRadius.edges[$index].node.stop.parentStation.gtfsId"),
        name = name.requireNotBlank("stopsByRadius.edges[$index].node.stop.parentStation.name"),
        latitude = lat.requireValidLatitude("stopsByRadius.edges[$index].node.stop.parentStation.lat"),
        longitude = lon.requireValidLongitude("stopsByRadius.edges[$index].node.stop.parentStation.lon"),
        kind = NetworkTransitLocationKind.STATION,
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
    )

private fun LocationType?.toNetworkKind(): NetworkTransitLocationKind = when (this) {
    LocationType.STOP, null -> NetworkTransitLocationKind.STOP
    LocationType.STATION -> NetworkTransitLocationKind.STATION
    else -> throw NetworkFailure.InvalidPayload("stop.locationType")
}

private fun Double?.requireValidLatitude(field: String): Double =
    this?.takeIf { it.isFinite() && it in -90.0..90.0 }
        ?: throw NetworkFailure.InvalidPayload(field)

private fun Double?.requireValidLongitude(field: String): Double =
    this?.takeIf { it.isFinite() && it in -180.0..180.0 }
        ?: throw NetworkFailure.InvalidPayload(field)

private fun String.requireNotBlank(field: String): String =
    takeUnless(String::isBlank) ?: throw NetworkFailure.InvalidPayload(field)
