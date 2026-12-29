package com.proj.hslnav.core.database.ongoing

data class StoredOngoingJourney(
    val info: StoredOngoingJourneyInfo,
    val fixes: List<StoredPlayerFix>,
    val sightings: List<StoredVehicleSighting>,
    val trips: List<StoredVehicleTrip>,
    val offlinePeriods: List<StoredOfflinePeriod>,
    val answers: List<StoredVehicleAnswer>,
)

/** @property outcome set once the **Ongoing Journey** has been accepted or found to have no rides. */
data class StoredOngoingJourneyInfo(
    val id: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val outcome: String?,
)

data class StoredPlayerFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val atEpochMillis: Long,
    val isFake: Boolean,
)

/** [tripId] and [serviceDate] point to a [StoredVehicleTrip], or are null while it is unknown. */
data class StoredVehicleSighting(
    val operatorId: Int,
    val vehicleNumber: Int,
    val mode: String,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val latitude: Double,
    val longitude: Double,
    val positionSource: String,
    val atEpochMillis: Long,
    val currentStopId: String?,
    val nextStopId: String?,
    val tripId: String?,
    val serviceDate: String?,
)

data class StoredVehicleTrip(
    val tripId: String,
    val serviceDate: String,
    val stops: String,
)

data class StoredOfflinePeriod(
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
)

/**
 * @property offeredVehicles the vehicles behind each choice, the one the player saw first.
 * @property chosenVehicles the vehicles behind the player's choice, empty for "Not sure". Older versions
 * saved only the one the player saw.
 */
data class StoredVehicleAnswer(
    val rideStartedAtEpochMillis: Long,
    val offeredVehicles: List<List<String>>,
    val chosenVehicles: List<String>,
)
