package com.proj.hslnav.core.model

/**
 * Where the player was during an **Ongoing Journey**.
 *
 * @property isFake true when Android marks the location as coming from a mock provider.
 */
data class PlayerFix(
    val position: GeoPoint,
    val accuracyMeters: Float,
    val atEpochMillis: Long,
    val isFake: Boolean = false,
)

/**
 * A part of an **Ongoing Journey** in which **Live Vehicles** could not be seen.
 *
 * @property endedAtEpochMillis null while the phone is still offline.
 */
data class OfflinePeriod(
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
)

/**
 * What the player said about an **Undecided Ride**.
 *
 * @property offered the vehicles behind each choice, which had served the same **Transit Locations**.
 * Older app versions saved only the ones the player saw.
 * @property chosen every vehicle behind the player's choice, or none for "Not sure".
 */
data class VehicleAnswer(
    val rideStartedAtEpochMillis: Long,
    val offered: List<List<LiveVehicleId>>,
    val chosen: List<LiveVehicleId>,
)

/**
 * How an **Ongoing Journey** ended.
 *
 * @property acceptedJourneyId null when it had no **Verified Rides**, so there is no **Journey**.
 */
data class OngoingJourneyOutcome(
    val acceptedJourneyId: String?,
    val rejected: List<RejectedRide>,
)
