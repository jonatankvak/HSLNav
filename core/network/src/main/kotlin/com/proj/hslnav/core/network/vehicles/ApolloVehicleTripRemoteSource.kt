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
    id = gtfsId.requireNotBlank("fuzzyTrip.gtfsId"),
    stops = stops.map { stop ->
        NetworkVehicleTripStop(
            location = stop.toNetworkLocation(),
            parentStation = stop.parentStation?.toNetworkLocation(),
        )
    },
)

private fun VehicleTripQuery.Stop.toNetworkLocation() = NetworkTransitLocation(
    id = gtfsId.requireNotBlank("fuzzyTrip.stops.gtfsId"),
    name = name.requireNotBlank("fuzzyTrip.stops.name"),
    latitude = lat.requireCoordinate(-90.0..90.0, "fuzzyTrip.stops.lat"),
    longitude = lon.requireCoordinate(-180.0..180.0, "fuzzyTrip.stops.lon"),
    kind = when (locationType) {
        LocationType.STOP, null -> NetworkTransitLocationKind.STOP
        LocationType.STATION -> NetworkTransitLocationKind.STATION
        else -> throw NetworkFailure.InvalidPayload("fuzzyTrip.stops.locationType")
    },
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
)

private fun VehicleTripQuery.ParentStation.toNetworkLocation() = NetworkTransitLocation(
    id = gtfsId.requireNotBlank("fuzzyTrip.stops.parentStation.gtfsId"),
    name = name.requireNotBlank("fuzzyTrip.stops.parentStation.name"),
    latitude = lat.requireCoordinate(-90.0..90.0, "fuzzyTrip.stops.parentStation.lat"),
    longitude = lon.requireCoordinate(-180.0..180.0, "fuzzyTrip.stops.parentStation.lon"),
    kind = NetworkTransitLocationKind.STATION,
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toNetworkMode() },
)

private fun String.requireNotBlank(field: String): String =
    takeUnless(String::isBlank) ?: throw NetworkFailure.InvalidPayload(field)

private fun Double?.requireCoordinate(range: ClosedFloatingPointRange<Double>, field: String): Double =
    takeIf { it != null && it.isFinite() && it in range }
        ?: throw NetworkFailure.InvalidPayload(field)
