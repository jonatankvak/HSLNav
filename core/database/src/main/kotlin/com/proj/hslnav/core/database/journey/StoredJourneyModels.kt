package com.proj.hslnav.core.database.journey

data class StoredJourney(
    val id: String,
    val title: String,
    val source: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val visitedStops: List<StoredJourneyStop>,
    val pathPoints: List<StoredJourneyPathPoint>,
    val rides: List<StoredJourneyRide> = emptyList(),
)

data class StoredJourneyStop(
    val stopId: String,
    val stopName: String,
    val stopLatitude: Double,
    val stopLongitude: Double,
    val stopKind: String,
    val modes: Set<String>,
    val visitedAtEpochMillis: Long,
    val parentStationId: String? = null,
    val parentStationName: String? = null,
    val parentStationLatitude: Double? = null,
    val parentStationLongitude: Double? = null,
)

data class StoredJourneyPathPoint(
    val latitude: Double,
    val longitude: Double,
    val recordedAtEpochMillis: Long,
)

/**
 * Vehicle details are null when the player was not sure which vehicle it was. Only [mode] can still
 * be known then.
 */
data class StoredJourneyRide(
    val mode: String?,
    val routeId: String?,
    val routeName: String?,
    val directionId: Int?,
    val tripId: String?,
    val serviceDate: String?,
    val boardingStopId: String,
    val boardedAtEpochMillis: Long,
    val exitStopId: String,
    val exitedAtEpochMillis: Long,
)
