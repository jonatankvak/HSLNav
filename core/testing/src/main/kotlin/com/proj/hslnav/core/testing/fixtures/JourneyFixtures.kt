package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

fun sampleJourney(
    id: String = "sim-metro-1",
    title: String = "Metro Central Loop",
    source: JourneySource = JourneySource.SIMULATED,
    visitedStops: List<JourneyVisitedStop>? = null,
    startedAtEpochMillis: Long = DEFAULT_JOURNEY_START_EPOCH_MILLIS,
): Journey {
    val resolvedStops = visitedStops ?: defaultMetroVisitedStops(startedAtEpochMillis)
    val finishedAtEpochMillis = resolvedStops
        .maxOfOrNull(JourneyVisitedStop::visitedAtEpochMillis)
        ?.coerceAtLeast(startedAtEpochMillis)
        ?: (startedAtEpochMillis + DEFAULT_JOURNEY_DURATION_MILLIS)

    val path = if (resolvedStops.isNotEmpty()) {
        resolvedStops.map { stop ->
            JourneyPathPoint(
                position = stop.stopPosition,
                recordedAtEpochMillis = stop.visitedAtEpochMillis,
            )
        }
    } else {
        listOf(
            JourneyPathPoint(HelsinkiTestCoordinates.Rautatientori, startedAtEpochMillis),
            JourneyPathPoint(HelsinkiTestCoordinates.Kamppi, finishedAtEpochMillis),
        )
    }

    return Journey(
        id = id,
        title = title,
        source = source,
        startedAtEpochMillis = startedAtEpochMillis,
        finishedAtEpochMillis = finishedAtEpochMillis,
        visitedStops = resolvedStops,
        path = path,
    )
}

fun sampleSimulatedMetroJourney(
    id: String = "sim-metro-1",
    startedAtEpochMillis: Long = DEFAULT_JOURNEY_START_EPOCH_MILLIS,
): Journey = sampleJourney(
    id = id,
    title = "Metro Central Loop",
    source = JourneySource.SIMULATED,
    visitedStops = defaultMetroVisitedStops(startedAtEpochMillis),
    startedAtEpochMillis = startedAtEpochMillis,
)

fun sampleLiveTramJourney(
    id: String = "live-tram-1",
    startedAtEpochMillis: Long = DEFAULT_JOURNEY_START_EPOCH_MILLIS,
): Journey = sampleJourney(
    id = id,
    title = "Tram Lasipalatsi to Rautatientori",
    source = JourneySource.LIVE_GPS,
    visitedStops = listOf(
        sampleJourneyVisitedStop(
            location = lasipalatsiStop(),
            visitedAtEpochMillis = startedAtEpochMillis + 2_000L,
        ),
        sampleJourneyVisitedStop(
            location = rautatientoriStation(),
            visitedAtEpochMillis = startedAtEpochMillis + 8_000L,
        ),
    ),
    startedAtEpochMillis = startedAtEpochMillis,
)

private fun defaultMetroVisitedStops(
    startedAtEpochMillis: Long = DEFAULT_JOURNEY_START_EPOCH_MILLIS,
): List<JourneyVisitedStop> {
    val kamppiPlatform = sampleTransitLocation(
        id = "HSL:1020602",
        name = "Kamppi platform 1",
        position = HelsinkiTestCoordinates.Kamppi,
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.METRO),
    )
    return listOf(
        sampleJourneyVisitedStop(
            location = rautatientoriStation(),
            visitedAtEpochMillis = startedAtEpochMillis + 2_000L,
        ),
        sampleJourneyVisitedStop(
            location = kamppiPlatform,
            visitedAtEpochMillis = startedAtEpochMillis + 10_000L,
            parentStation = kamppiStation(),
        ),
    )
}

private const val DEFAULT_JOURNEY_START_EPOCH_MILLIS: Long = 10_000L
private const val DEFAULT_JOURNEY_DURATION_MILLIS: Long = 10_000L
