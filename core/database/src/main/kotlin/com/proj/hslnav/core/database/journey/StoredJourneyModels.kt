package com.proj.hslnav.core.database.journey

data class StoredJourney(
    val id: String,
    val title: String,
    val source: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val visitedStops: List<StoredJourneyStop>,
    val pathPoints: List<StoredJourneyPathPoint>,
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
