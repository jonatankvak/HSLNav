package com.proj.hslnav.core.network.vehicles

import com.apollographql.apollo.ApolloClient
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.di.DigitransitApiKey
import com.proj.hslnav.core.network.digitransit.generated.VehicleTripQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.queryData
import com.proj.hslnav.core.network.toNetworkMode
import javax.inject.Inject

class ApolloVehicleTripRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : VehicleTripRemoteSource {
    override suspend fun findTrip(key: NetworkTripKey): NetworkVehicleTrip? {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()

        val query = VehicleTripQuery(
            routeId = key.routeId,
            directionId = key.directionId,
            serviceDate = key.serviceDate,
            departureSeconds = key.departureSeconds,
        )
        return apolloClient.queryData(query).fuzzyTrip?.toNetworkVehicleTrip()
    }
}

/** One unusable stop rejects the whole trip, because a gap would silently drop a stop from a ride. */
private fun VehicleTripQuery.FuzzyTrip.toNetworkVehicleTrip() = NetworkVehicleTrip(
    id = gtfsId,
    stops = stops.map { stop ->
        NetworkVehicleTripStop(
            location = stop.toNetworkLocation(),
            parentStation = stop.parentStation?.toNetworkLocation(),
        )
    },
)

private fun VehicleTripQuery.Stop.toNetworkLocation() = NetworkTransitLocation(
    id = gtfsId,
    name = name,
    latitude = lat ?: throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.lat"),
    longitude = lon ?: throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.lon"),
    kind = when (locationType) {
        LocationType.STOP -> NetworkTransitLocationKind.STOP
        LocationType.STATION -> NetworkTransitLocationKind.STATION
        else -> throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.locationType")
    },
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
)

private fun VehicleTripQuery.ParentStation.toNetworkLocation() = NetworkTransitLocation(
    id = gtfsId,
    name = name,
    latitude = lat ?: throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.parentStation.lat"),
    longitude = lon ?: throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.parentStation.lon"),
    kind = NetworkTransitLocationKind.STATION,
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
)
