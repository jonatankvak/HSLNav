package com.proj.hslnav.core.network.nearby

import com.apollographql.apollo.ApolloClient
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.queryData
import com.proj.hslnav.core.network.requireGeoPoint
import com.proj.hslnav.core.network.requireLocationKind
import com.proj.hslnav.core.network.requireNotBlank
import com.proj.hslnav.core.network.toTransitMode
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
            edge.toNearbyTransitItem(index)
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

private fun NearbyTransitQuery.Edge?.toNearbyTransitItem(index: Int): NearbyTransitItem {
    val node = this?.node
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node")
    val stop = node.stop
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.stop")
    val distance = node.distance
        ?: throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.distance")
    if (distance < 0) {
        throw NetworkFailure.InvalidPayload("stopsByRadius.edges[$index].node.distance")
    }

    return NearbyTransitItem(
        location = stop.toTransitLocation(index),
        walkingDistanceMeters = distance,
        parentStation = stop.parentStation?.toTransitLocation(index),
    )
}

private fun List<NearbyTransitItem>.mergeDuplicateLocations(): List<NearbyTransitItem> =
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

private fun NearbyTransitQuery.Stop.toTransitLocation(index: Int): TransitLocation {
    val field = "stopsByRadius.edges[$index].node.stop"
    return TransitLocation(
        id = gtfsId.requireNotBlank("$field.gtfsId"),
        name = name.requireNotBlank("$field.name"),
        position = requireGeoPoint(lat, lon, "$field.lat/lon"),
        kind = locationType.requireLocationKind("$field.locationType"),
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toTransitMode() },
    )
}

private fun NearbyTransitQuery.ParentStation.toTransitLocation(index: Int): TransitLocation {
    val field = "stopsByRadius.edges[$index].node.stop.parentStation"
    return TransitLocation(
        id = gtfsId.requireNotBlank("$field.gtfsId"),
        name = name.requireNotBlank("$field.name"),
        position = requireGeoPoint(lat, lon, "$field.lat/lon"),
        kind = TransitLocationKind.STATION,
        modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toTransitMode() },
    )
}
