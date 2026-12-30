@file:OptIn(com.apollographql.apollo.annotations.ApolloExperimental::class)

package com.proj.hslnav.core.network.vehicles

import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.apollographql.apollo.testing.enqueueTestResponse
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.digitransit.generated.VehicleTripQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode as GraphQlTransitMode
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApolloVehicleTripRemoteSourceTest {
    private val client = ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
    private val source = ApolloVehicleTripRemoteSource(client, "test-key")

    @Test
    fun mapsStopsInTravelOrderWithTheirStations() = runTest {
        enqueueTrip(stop("HSL:2", parentStationId = "HSL:20"), stop("HSL:1"), stop("HSL:2"))

        val trip = source.findTrip(KEY)

        assertEquals("HSL:trip", trip?.id)
        assertEquals(KEY.serviceDate, trip?.serviceDate)
        assertEquals(listOf("HSL:2", "HSL:1", "HSL:2"), trip?.stops?.map { it.location.id })
        val first = trip?.stops?.first()
        assertEquals("HSL:20", first?.parentStation?.id)
        assertEquals(TransitLocationKind.STATION, first?.parentStation?.kind)
        assertEquals(setOf(TransitMode.METRO), first?.location?.modes)
        assertNull(trip?.stops?.last()?.parentStation)
    }

    @Test
    fun unknownTripIsNull() = runTest {
        client.enqueueTestResponse(QUERY, VehicleTripQuery.Data(fuzzyTrip = null))

        assertNull(source.findTrip(KEY))
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun stopWithoutCoordinatesRejectsTheTrip() = runTest {
        enqueueTrip(stop("HSL:1"), stop("HSL:2", latitude = null))

        source.findTrip(KEY)
    }

    @Test
    fun nullLocationTypeDefaultsToStop() = runTest {
        enqueueTrip(stop("HSL:1", locationType = null))

        val trip = source.findTrip(KEY)

        assertEquals(TransitLocationKind.STOP, trip?.stops?.single()?.location?.kind)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun blankTripIdRejectsTheTrip() = runTest {
        enqueueTrip(stop("HSL:1"), tripId = "   ")

        source.findTrip(KEY)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun blankStopNameRejectsTheTrip() = runTest {
        enqueueTrip(stop("HSL:1", name = " "))

        source.findTrip(KEY)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun blankParentStationNameRejectsTheTrip() = runTest {
        enqueueTrip(stop("HSL:1", parentStationId = "HSL:10", parentStationName = ""))

        source.findTrip(KEY)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun nonFiniteOrOutOfRangeCoordinatesRejectTheTrip() = runTest {
        enqueueTrip(stop("HSL:1", latitude = Double.NaN))

        source.findTrip(KEY)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun outOfRangeLongitudeRejectsTheTrip() = runTest {
        enqueueTrip(stop("HSL:1", longitude = 181.0))

        source.findTrip(KEY)
    }

    @Test(expected = NetworkFailure.Configuration::class)
    fun missingApiKeyFailsBeforeNetworkExecution() = runTest {
        ApolloVehicleTripRemoteSource(client, "").findTrip(KEY)
    }

    private fun enqueueTrip(vararg stops: VehicleTripQuery.Stop, tripId: String = "HSL:trip") =
        client.enqueueTestResponse(
            QUERY,
            VehicleTripQuery.Data(VehicleTripQuery.FuzzyTrip(gtfsId = tripId, stops = stops.toList())),
        )

    private fun stop(
        id: String,
        name: String = "Stop $id",
        latitude: Double? = 60.17,
        longitude: Double? = 24.94,
        locationType: LocationType? = LocationType.STOP,
        parentStationId: String? = null,
        parentStationName: String? = parentStationId?.let { "Station $it" },
    ) = VehicleTripQuery.Stop(
        gtfsId = id,
        name = name,
        lat = latitude,
        lon = longitude,
        locationType = locationType,
        routes = listOf(VehicleTripQuery.Route(GraphQlTransitMode.SUBWAY)),
        parentStation = parentStationId?.let {
            VehicleTripQuery.ParentStation(
                gtfsId = it,
                name = parentStationName ?: "Station $it",
                lat = 60.17,
                lon = 24.94,
                locationType = LocationType.STATION,
                routes = listOf(VehicleTripQuery.Route1(GraphQlTransitMode.SUBWAY)),
            )
        },
    )

    private companion object {
        val KEY = NetworkTripKey("HSL:31M1", directionId = 0, LocalDate.of(2026, 12, 23), departureSeconds = 76_000)
        val QUERY = VehicleTripQuery("HSL:31M1", 0, "2026-12-23", 76_000)
    }
}
