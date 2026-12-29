package com.proj.hslnav.core.model

import java.time.LocalDate

enum class JourneySource {
    LIVE_GPS,

    /** Played back without travelling. The app no longer makes these, but keeps the ones already accepted. */
    SIMULATED,
}

data class JourneyVisitedStop(
    val stopId: String,
    val stopName: String,
    val stopPosition: GeoPoint,
    val stopKind: TransitLocationKind,
    val modes: Set<TransitMode>,
    val visitedAtEpochMillis: Long,
    val parentStationId: String? = null,
    val parentStationName: String? = null,
    val parentStationPosition: GeoPoint? = null,
) {
    init {
        require(stopId.isNotBlank()) { "Stop ID must not be blank." }
        require(stopName.isNotBlank()) { "Stop name must not be blank." }
        require(parentStationId == null || parentStationId.isNotBlank()) {
            "Parent station ID must be null or not blank."
        }
        require(parentStationName == null || parentStationName.isNotBlank()) {
            "Parent station name must be null or not blank."
        }
        val hasParentId = parentStationId != null
        val hasParentName = parentStationName != null
        val hasParentPosition = parentStationPosition != null
        require((hasParentId == hasParentName) && (hasParentId == hasParentPosition)) {
            "Parent station fields must either all be provided or all be null."
        }
    }

    val transitLocationId: String
        get() = parentStationId ?: stopId

    fun toStopLocation(): TransitLocation = TransitLocation(
        id = stopId,
        name = stopName,
        position = stopPosition,
        kind = stopKind,
        modes = modes,
    )

    fun parentStationLocationOrNull(): TransitLocation? {
        val id = parentStationId
        val name = parentStationName
        val position = parentStationPosition
        return if (id != null && name != null && position != null) {
            TransitLocation(
                id = id,
                name = name,
                position = position,
                kind = TransitLocationKind.STATION,
                modes = modes,
            )
        } else {
            null
        }
    }

    fun toTransitLocation(): TransitLocation = parentStationLocationOrNull() ?: toStopLocation()
}

data class JourneyPathPoint(
    val position: GeoPoint,
    val recordedAtEpochMillis: Long,
)

/**
 * What a **Journey** keeps about one of its **Ride**s. No reward uses it yet.
 *
 * @property vehicle null when the player was not sure which vehicle it was.
 * @property mode also known without a [vehicle] when every vehicle it could have been has the same one.
 */
data class JourneyRide(
    val vehicle: JourneyRideVehicle?,
    val boardingStopId: String,
    val boardedAtEpochMillis: Long,
    val exitStopId: String,
    val exitedAtEpochMillis: Long,
    val mode: TransitMode? = vehicle?.mode,
)

data class JourneyRideVehicle(
    val mode: TransitMode,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val tripId: String?,
    val serviceDate: LocalDate?,
)

/** @property rides empty for simulated **Journeys** and those accepted before rides were saved. */
data class Journey(
    val id: String,
    val title: String,
    val source: JourneySource,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val visitedStops: List<JourneyVisitedStop>,
    val path: List<JourneyPathPoint>,
    val rides: List<JourneyRide> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "Journey ID must not be blank." }
        require(title.isNotBlank()) { "Journey title must not be blank." }
        require(finishedAtEpochMillis >= startedAtEpochMillis) {
            "Journey finish time must not precede start time."
        }
    }

    companion object {
        val ChronologicalOrder: Comparator<Journey> =
            compareBy(Journey::startedAtEpochMillis, Journey::finishedAtEpochMillis, Journey::id)
    }
}
