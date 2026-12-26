package com.proj.hslnav.core.model

enum class JourneySource {
    LIVE_GPS,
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

data class Journey(
    val id: String,
    val title: String,
    val source: JourneySource,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
    val visitedStops: List<JourneyVisitedStop>,
    val path: List<JourneyPathPoint>,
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
