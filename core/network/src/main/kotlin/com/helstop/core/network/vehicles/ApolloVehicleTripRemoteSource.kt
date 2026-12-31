package com.helstop.core.network.vehicles

import com.apollographql.apollo.ApolloClient
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.VehicleTrip
import com.helstop.core.model.VehicleTripStop
import com.helstop.core.network.NetworkFailure
import com.helstop.core.network.di.DigitransitApiKey
import com.helstop.core.network.digitransit.generated.VehicleTripQuery
import com.helstop.core.network.queryData
import com.helstop.core.network.requireGeoPoint
import com.helstop.core.network.requireLocationKind
import com.helstop.core.network.requireNotBlank
import com.helstop.core.network.toTransitMode
import java.time.LocalDate
import javax.inject.Inject

class ApolloVehicleTripRemoteSource @Inject constructor(
    private val apolloClient: ApolloClient,
    @DigitransitApiKey private val apiKey: String,
) : VehicleTripRemoteSource {
    override suspend fun findTrip(key: NetworkTripKey): VehicleTrip? {
        if (apiKey.isBlank()) throw NetworkFailure.Configuration()

        val query = VehicleTripQuery(
            routeId = key.routeId,
            directionId = key.directionId,
            serviceDate = key.serviceDate.toString(),
            departureSeconds = key.departureSeconds,
        )
        return apolloClient.queryData(query).fuzzyTrip?.toVehicleTrip(key.serviceDate)
    }
}

/** One unusable stop rejects the whole trip, because a gap would silently drop a stop from a ride. */
private fun VehicleTripQuery.FuzzyTrip.toVehicleTrip(serviceDate: LocalDate) = VehicleTrip(
    id = gtfsId.requireNotBlank("fuzzyTrip.gtfsId"),
    serviceDate = serviceDate,
    stops = stops.map { stop ->
        VehicleTripStop(
            location = stop.toTransitLocation(),
            parentStation = stop.parentStation?.toTransitLocation(),
        )
    },
)

private fun VehicleTripQuery.Stop.toTransitLocation() = TransitLocation(
    id = gtfsId.requireNotBlank("fuzzyTrip.stops.gtfsId"),
    name = name.requireNotBlank("fuzzyTrip.stops.name"),
    position = requireGeoPoint(lat, lon, "fuzzyTrip.stops.lat/lon"),
    kind = locationType.requireLocationKind("fuzzyTrip.stops.locationType"),
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toTransitMode() },
)

private fun VehicleTripQuery.ParentStation.toTransitLocation() = TransitLocation(
    id = gtfsId.requireNotBlank("fuzzyTrip.stops.parentStation.gtfsId"),
    name = name.requireNotBlank("fuzzyTrip.stops.parentStation.name"),
    position = requireGeoPoint(lat, lon, "fuzzyTrip.stops.parentStation.lat/lon"),
    kind = TransitLocationKind.STATION,
    modes = routes.orEmpty().mapTo(linkedSetOf()) { it.mode.toTransitMode() },
)
