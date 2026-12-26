package com.proj.hslnav.core.network.vehicles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HfpTopicsTest {
    @Test
    fun areaInsideOneCellUsesOneTopic() {
        val topics = NetworkVehicleFilter.Around(latitude = 60.175, longitude = 24.935, radiusMeters = 100)
            .toHfpTopics()

        assertEquals(setOf(cellTopic("60;24/19/73")), topics)
    }

    @Test
    fun areaAcrossCellBordersCoversEveryTouchedCell() {
        val topics = NetworkVehicleFilter.Around(latitude = 60.1999, longitude = 24.9999, radiusMeters = 100)
            .toHfpTopics()

        assertEquals(
            setOf(
                cellTopic("60;24/19/99"),
                cellTopic("60;25/10/90"),
                cellTopic("60;24/29/09"),
                cellTopic("60;25/20/00"),
            ),
            topics,
        )
    }

    @Test
    fun areaOutsideTheFeedsCoordinateSchemeHasNoTopics() {
        val mountainView = NetworkVehicleFilter.Around(latitude = 37.42, longitude = -122.08, radiusMeters = 300)

        assertEquals(emptySet<String>(), mountainView.toHfpTopics())
    }

    @Test
    fun vehicleNumbersArePaddedToTheLengthTheFeedRequires() {
        val vehicle = NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = 40, vehicleNumber = 446))

        assertEquals(setOf("/hfp/v2/journey/ongoing/vp/+/0040/00446/#"), vehicle.toHfpTopics())
    }

    @Test
    fun combinedFiltersSubscribeToEveryTopicOnce() {
        val vehicle = NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = 40, vehicleNumber = 446))
        val nearby = NetworkVehicleFilter.Around(latitude = 60.17, longitude = 24.94, radiusMeters = 300)

        assertEquals(
            vehicle.toHfpTopics() + nearby.toHfpTopics(),
            NetworkVehicleFilter.AnyOf(listOf(vehicle, nearby, vehicle)).toHfpTopics(),
        )
    }

    @Test
    fun polarAndOutOfFeedCoordinatesReturnEmptyTopicsWithoutThrowing() {
        val outsideFeed = listOf(
            NetworkVehicleFilter.Around(latitude = 89.5, longitude = 24.94, radiusMeters = 300),
            NetworkVehicleFilter.Around(latitude = 90.0, longitude = 24.94, radiusMeters = 300),
            NetworkVehicleFilter.Around(latitude = -90.0, longitude = 24.94, radiusMeters = 300),
            NetworkVehicleFilter.Around(latitude = 60.17, longitude = 181.0, radiusMeters = 300),
        )

        outsideFeed.forEach { filter ->
            assertEquals(emptySet<String>(), filter.toHfpTopics())
        }
    }

    @Test
    fun rejectsNonFiniteCoordinatesInvalidRadiusAndNegativeVehicleIds() {
        val invalidFilters = listOf(
            NetworkVehicleFilter.Around(latitude = Double.NaN, longitude = 24.94, radiusMeters = 300),
            NetworkVehicleFilter.Around(latitude = 60.17, longitude = Double.POSITIVE_INFINITY, radiusMeters = 300),
            NetworkVehicleFilter.Around(latitude = 60.17, longitude = 24.94, radiusMeters = 0),
            NetworkVehicleFilter.Around(latitude = 60.17, longitude = 24.94, radiusMeters = -10),
            NetworkVehicleFilter.Around(latitude = 60.17, longitude = 24.94, radiusMeters = 10_000),
            NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = -1, vehicleNumber = 446)),
            NetworkVehicleFilter.Vehicle(NetworkVehicleId(operatorId = 40, vehicleNumber = -1)),
        )

        invalidFilters.forEach { filter ->
            assertThrows(IllegalArgumentException::class.java) { filter.toHfpTopics() }
        }
    }

    private fun cellTopic(geohash: String) = "/hfp/v2/journey/ongoing/vp/+/+/+/+/+/+/+/+/+/$geohash/#"
}
