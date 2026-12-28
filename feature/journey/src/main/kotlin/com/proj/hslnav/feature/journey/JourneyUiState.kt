package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.SimulatedJourney
import com.proj.hslnav.core.model.SimulatedJourneyStop

/** Playback time between two path points: the 80 points of a curated journey take 12 seconds. */
internal const val PathPointIntervalMillis = 150L

data class JourneyUiState(
    val simulatedJourney: SimulatedJourney,
    val pathIndex: Int = 0,
    val isFinished: Boolean = false,
    val deselectedStopIds: Set<String> = emptySet(),
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val acceptedJourneyId: String? = null,
    val isJourneyUnavailable: Boolean = false,
    val isLoading: Boolean = false,
) {
    val isReady: Boolean = !isLoading && !isJourneyUnavailable

    val elapsedMillis: Long = pathIndex * PathPointIntervalMillis

    val detectedStops: List<SimulatedJourneyStop> =
        simulatedJourney.stops.filter { it.pathIndex <= pathIndex }

    val keptStops: List<SimulatedJourneyStop> =
        detectedStops.filter { it.location.id !in deselectedStopIds }
}

internal fun JourneyUiState.toJourney(id: String, startedAtEpochMillis: Long): Journey = Journey(
    id = id,
    title = simulatedJourney.title,
    source = JourneySource.SIMULATED,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = startedAtEpochMillis + elapsedMillis,
    visitedStops = keptStops.map { stop ->
        JourneyVisitedStop(
            stopId = stop.location.id,
            stopName = stop.location.name,
            stopPosition = stop.location.position,
            stopKind = stop.location.kind,
            modes = stop.location.modes,
            visitedAtEpochMillis = startedAtEpochMillis + stop.pathIndex * PathPointIntervalMillis,
            parentStationId = stop.parentStation?.id,
            parentStationName = stop.parentStation?.name,
            parentStationPosition = stop.parentStation?.position,
        )
    },
    path = simulatedJourney.path.take(pathIndex + 1).mapIndexed { index, position ->
        JourneyPathPoint(
            position = position,
            recordedAtEpochMillis = startedAtEpochMillis + index * PathPointIntervalMillis,
        )
    },
)
