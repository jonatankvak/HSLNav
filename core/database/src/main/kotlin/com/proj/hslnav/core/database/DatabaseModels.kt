package com.proj.hslnav.core.database

data class DatabaseJourney(
    val id: String,
    val title: String,
    val source: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val visitedStops: List<DatabaseJourneyStop>,
    val pathPoints: List<DatabaseJourneyPathPoint>,
)

data class DatabaseJourneyStop(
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

data class DatabaseJourneyPathPoint(
    val latitude: Double,
    val longitude: Double,
    val recordedAtEpochMillis: Long,
)

data class DatabaseModeCatalogLocation(
    val catalogMode: String,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modes: Set<String>,
    val updatedAtEpochMillis: Long,
)
