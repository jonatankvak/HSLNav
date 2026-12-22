package com.proj.hslnav.core.model

/**
 * A curated ride along real HSL **Stops** that can be played back without travelling. [path] points
 * are evenly spaced along the ride.
 */
data class SimulatedJourney(
    val id: String,
    val title: String,
    val description: String,
    val mode: TransitMode,
    val stops: List<SimulatedJourneyStop>,
    val path: List<GeoPoint>,
)

/** [pathIndex] is the point in [SimulatedJourney.path] where the ride reaches this **Stop**. */
data class SimulatedJourneyStop(
    val location: TransitLocation,
    val parentStation: TransitLocation?,
    val pathIndex: Int,
)
