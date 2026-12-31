package com.proj.hslnav.core.network.nearby

import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.digitransit.generated.NearbyTransitQuery
import com.proj.hslnav.core.network.digitransit.generated.type.LocationType
import com.proj.hslnav.core.network.digitransit.generated.type.TransitMode as GraphQlTransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NearbyTransitResponseMapperTest {
    @Test
    fun keepsEveryPlatformWithItsParentStationUngrouped() {
        val response = NearbyTransitQuery.Data(
            stopsByRadius = NearbyTransitQuery.StopsByRadius(
                edges = listOf(
                    edge("HSL:platform-1", 180, GraphQlTransitMode.RAIL),
                    edge("HSL:platform-2", 120, GraphQlTransitMode.SUBWAY),
                ),
            ),
        )

        val entries = response.toNetworkNearbyTransitData().entries

        assertEquals(listOf("HSL:platform-1", "HSL:platform-2"), entries.map { it.location.id })
        assertEquals(listOf(180, 120), entries.map { it.walkingDistanceMeters })
        entries.forEach { entry ->
            assertEquals(TransitLocationKind.STOP, entry.location.kind)
            assertEquals("HSL:station", entry.parentStation?.id)
            assertEquals(TransitLocationKind.STATION, entry.parentStation?.kind)
        }
    }

    @Test(expected = NetworkFailure.InvalidPayload::class)
    fun rejectsAnItemWithoutWalkingDistance() {
        NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(
                listOf(
                    NearbyTransitQuery.Edge(
                        NearbyTransitQuery.Node(
                            distance = null,
                            stop = stop("HSL:platform", GraphQlTransitMode.BUS),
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
                    edge("HSL:valid", 90, GraphQlTransitMode.BUS),
                    NearbyTransitQuery.Edge(node = null),
                ),
            ),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:valid"), mapped.entries.map { it.location.id })
        assertFalse(mapped.cacheable)
    }

    @Test
    fun skipsEdgesWithMalformedCoordinatesAndMarksNonCacheable() {
        val badLatEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 50,
                stop = stop("HSL:bad-lat", GraphQlTransitMode.BUS).copy(lat = 95.0),
            ),
        )
        val nanLonEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 60,
                stop = stop("HSL:nan-lon", GraphQlTransitMode.BUS).copy(lon = Double.NaN),
            ),
        )
        val badParentEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 70,
                stop = stop("HSL:bad-parent", GraphQlTransitMode.BUS).copy(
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
                listOf(badLatEdge, nanLonEdge, badParentEdge, edge("HSL:good", 120, GraphQlTransitMode.TRAM)),
            ),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:good"), mapped.entries.map { it.location.id })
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
                            stop = stop("HSL:inf-lat", GraphQlTransitMode.BUS).copy(lat = Double.POSITIVE_INFINITY),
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
                stop = stop("HSL:null-type", GraphQlTransitMode.TRAM).copy(locationType = null),
            ),
        )
        val entranceEdge = NearbyTransitQuery.Edge(
            node = NearbyTransitQuery.Node(
                distance = 40,
                stop = stop("HSL:entrance", GraphQlTransitMode.TRAM).copy(locationType = LocationType.ENTRANCE),
            ),
        )

        val mapped = NearbyTransitQuery.Data(
            NearbyTransitQuery.StopsByRadius(listOf(nullTypeEdge, entranceEdge)),
        ).toNetworkNearbyTransitData()

        assertEquals(listOf("HSL:null-type"), mapped.entries.map { it.location.id })
        assertEquals(TransitLocationKind.STOP, mapped.entries.single().location.kind)
        assertFalse(mapped.cacheable)
    }
}

private fun edge(
    platformId: String,
    distance: Int,
    mode: GraphQlTransitMode,
) = NearbyTransitQuery.Edge(
    node = NearbyTransitQuery.Node(
        distance = distance,
        stop = stop(platformId, mode),
    ),
)

private fun stop(platformId: String, mode: GraphQlTransitMode) = NearbyTransitQuery.Stop(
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
