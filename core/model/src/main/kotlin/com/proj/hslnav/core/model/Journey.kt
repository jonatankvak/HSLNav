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
        val hasParentId = !parentStationId.isNullOrBlank()
        val hasParentName = !parentStationName.isNullOrBlank()
        val hasParentPosition = parentStationPosition != null
        require((hasParentId == hasParentName) && (hasParentId == hasParentPosition)) {
            "Parent station fields must either all be provided or all be null."
        }
    }

    val canonicalLocationId: String
        get() = parentStationId ?: stopId

    fun toCanonicalLocation(): TransitLocation =
        if (parentStationId != null && parentStationName != null && parentStationPosition != null) {
            TransitLocation(
                id = parentStationId,
                name = parentStationName,
                position = parentStationPosition,
                kind = TransitLocationKind.STATION,
                modes = modes,
            )
        } else {
            TransitLocation(
                id = stopId,
                name = stopName,
                position = stopPosition,
                kind = stopKind,
                modes = modes,
            )
        }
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
}
