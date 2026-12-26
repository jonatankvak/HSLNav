package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NearbyTransitResponseMapperTest {
    @Test
    fun keepsDirectPlatformAndParentStationProvenance() {
        val response = NearbyTransitQuery.Data(
            stopsByRadius = NearbyTransitQuery.StopsByRadius(
                edges = listOf(
                    edge("HSL:platform-1", 180, TransitMode.RAIL),
                    edge("HSL:platform-2", 120, TransitMode.SUBWAY),
                ),
            ),
        )

        val items = response.toNetworkNearbyTransitData().items

        assertEquals(2, items.size)
        assertEquals("HSL:platform-2", items.first().location.id)
        assertEquals(NetworkTransitLocationKind.STOP, items.first().location.kind)
        assertEquals("HSL:station", items.first().parentStation?.id)
        assertEquals(NetworkTransitLocationKind.STATION, items.first().parentStation?.kind)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun rejectsAnItemWithoutWalkingDistance() {
        NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    NearbyTransitQuery.Edge(
                        NearbyTransitQuery.Node(
                            distance = null,
                            stop = stop("HSL:platform", TransitMode.BUS),
                        ),
                    ),
                ),
            ),
        ).toNetworkNearbyTransitData()
    }

    @Test
    fun retainsValidItemsButRejectsMixedResponseFromCache() {
        val mapped = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    edge("HSL:valid", 90, TransitMode.BUS),
                    NearbyTransitQuery.Edge(node = null),
                ),
            ),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:valid"), mapped.items.map { it.location.id })
        assertFalse(mapped.cacheable)
    }

    @Test
    fun skipsEdgesWithMalformedCoordinatesAndMarksNonCacheable() {
        val badLatEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 50,
                stop = stop("HSL:bad-lat", TransitMode.BUS).copy(lat = 95.0),
            ),
        )
        val nanLonEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 60,
                stop = stop("HSL:nan-lon", TransitMode.BUS).copy(lon = Double.NaN),
            ),
        )
        val badParentEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 70,
                stop = stop("HSL:bad-parent", TransitMode.BUS).copy(
                    parentStation = NearbyTransitQuery.ParentStation(
                        gtfsId = "HSL:station",
                        name = "Central",
                        lat = 60.17,
                        lon = -181.0,
                        locationType = LocationType.STATION,
                        routes = emptyList(),
                    ),
                ),
            ),
        )

        val mapped = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(badLatEdge, nanLonEdge, badParentEdge, edge("HSL:good", 120, TransitMode.TRAM)),
            ),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:good"), mapped.items.map { it.location.id })
        assertFalse(mapped.cacheable)
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun throwsInvalidPayloadWhenAllEdgesHaveMalformedCoordinates() {
        NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    NearbyTransitQuery.Edge(
                        node = NearbyTransitQuery.Node(
                            distance = 50,
                            stop = stop("HSL:inf-lat", TransitMode.BUS).copy(lat = Double.POSITIVE_INFINITY),
                        ),
                    ),
                ),
            ),
        ).toNetworkNearbyTransitData()
    }

    @Test
    fun treatsNullLocationTypeAsStopAndRejectsUnsupportedLocationTypes() {
        val nullTypeEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 80,
                stop = stop("HSL:null-type", TransitMode.TRAM).copy(locationType = null),
            ),
        )
        val entranceEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 40,
                stop = stop("HSL:entrance", TransitMode.TRAM).copy(locationType = LocationType.ENTRANCE),
            ),
        )

        val mapped = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(listOf(nullTypeEdge, entranceEdge)),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:null-type"), mapped.items.map { it.location.id })
        assertEquals(NetworkTransitLocationKind.STOP, mapped.items.single().location.kind)
        assertFalse(mapped.cacheable)
    }
}

private fun edge(
    platformId: String,
    distance: Int,
    mode: TransitMode,
) = NearbyTransitQuery.Edge(
    node = NearbyTransitQuery.Node(
        distance = distance,
        stop = stop(platformId, mode),
    ),
)

private fun stop(platformId: String, mode: TransitMode) = NearbyTransitQuery.Stop(
    gtfsId = platformId,
    name = "Platform",
    lat = 60.17,
    lon = 24.94,
    locationType = LocationType.STOP,
    routes = listOf(NearbyTransitQuery.Route(mode)),
    parentStation = NearbyTransitQuery.ParentStation(
        gtfsId = "HSL:station",
        name = "Central",
        lat = 60.171,
        lon = 24.941,
        locationType = LocationType.STATION,
        routes = listOf(NearbyTransitQuery.Route1(mode)),
    ),
)
