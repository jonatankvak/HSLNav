package com.proj.hslnav.core.network.nearby

import com.apollographql.apollo.ApolloClient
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
    val entries = edges.mapIndexedNotNull { index, edge ->
        try {
            edge.toNearbyTransitEntry(index)
        } catch (_: NetworkFailure.InvalidPayload) {
            null
        }
    }
    if (edges.isNotEmpty() && entries.isEmpty()) {
        throw NetworkFailure.InvalidPayload("data.stopsByRadius.edges")
    }

    return NetworkNearbyTransitData(
        entries = entries,
        cacheable = entries.size == edges.size,
    )
}

private fun NearbyTransitQuery.Edge?.toNearbyTransitEntry(index: Int): NetworkNearbyTransitEntry {
    val field = "stopsByRadius.edges[$index].node"
    val stop = this?.node?.stop ?: throw NetworkFailure.InvalidPayload("$field.stop")
    val distance = node.distance?.takeIf { it >= 0 } ?: throw NetworkFailure.InvalidPayload("$field.distance")

    return NetworkNearbyTransitEntry(
        location = stop.toTransitLocation(index),
        walkingDistanceMeters = distance,
        parentStation = stop.parentStation?.toTransitLocation(index),
    )
}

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
