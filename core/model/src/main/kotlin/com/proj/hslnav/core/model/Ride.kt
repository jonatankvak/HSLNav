package com.proj.hslnav.core.model

import java.time.LocalDate

/** The vehicle of a **Ride** and the **Vehicle Trip** it was running. */
data class RideVehicle(
    val id: LiveVehicleId,
    val mode: TransitMode,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val tripId: String?,
    val serviceDate: LocalDate?,
)

data class RideStop(
    val stop: VehicleTripStop,
    val visitedAtEpochMillis: Long,
)

/**
 * A **Ride** on one vehicle.
 *
 * @property vehicle null when the player was not sure which vehicle it was.
 * @property stops every counted **Stop** in travel order, from **Boarding Stop** to **Exit Stop**.
 * @property mode also known without a [vehicle] when every vehicle it could have been has the same one.
 */
data class Ride(
    val vehicle: RideVehicle?,
    val stops: List<RideStop>,
    val mode: TransitMode? = vehicle?.mode,
) {
    init {
        require(stops.isNotEmpty()) { "A ride must have at least one stop." }
    }

    val boardingStop: RideStop get() = stops.first()
    val exitStop: RideStop get() = stops.last()
}

enum class RideStatus {
    /** The player is still on board, or got off so recently that the **Exit Stop** is not certain yet. */
    ONGOING,

    /** A **Pending Ride**: offline parts can only be checked once the phone is online. */
    PENDING,

    /** A **Verified Ride**. */
    VERIFIED,
}

/**
 * A **Ride** the player took, with every vehicle it could have been on.
 *
 * @property options best match first. There is more than one only when the vehicles would count
 * different **Transit Locations**, so the player has to be asked.
 */
data class MatchedRide(
    val status: RideStatus,
    val options: List<Ride>,
) {
    init {
        require(options.isNotEmpty()) { "A matched ride must have at least one option." }
    }

    val isUndecided: Boolean get() = options.size > 1

    /**
     * The answer "Not sure": only the **Transit Locations** every option shares, or null when there
     * are none. Where the platforms differ, it keeps the one of the best match.
     */
    fun sharedRide(): Ride? {
        if (!isUndecided) return options.single()
        val sharedIds = options
            .map { option -> option.stops.mapTo(hashSetOf()) { it.stop.transitLocationId } }
            .reduce { shared, ids -> shared.apply { retainAll(ids) } }
        return options.first().stops
            .filter { it.stop.transitLocationId in sharedIds }
            .takeIf { it.isNotEmpty() }
            ?.let { Ride(vehicle = null, stops = it, mode = options.map(Ride::mode).distinct().singleOrNull()) }
    }
}

/**
 * Travel that does not count as a **Ride**.
 *
 * @property vehicle null when no vehicle was matched.
 */
data class RejectedRide(
    val vehicle: RideVehicle?,
    val reason: RideRejectionReason,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long,
)

enum class RideRejectionReason {
    /** The player moved fast enough to be on a vehicle, but no **Live Vehicle** moved with them. */
    NO_MATCHING_VEHICLE,

    /** As above, but the phone was offline, so vehicles could not be seen. */
    NEVER_MATCHED_ONLINE,

    /** The player and the vehicle separated between **Stops**, or the player drove on past the **Stop**. */
    NOT_LEFT_AT_STOP,

    /** The player stayed near the vehicle, but too slowly to tell riding from walking or running. */
    NOT_CLEARLY_ON_BOARD,

    /** The player moved with the vehicle but not from one **Stop** to a later one. */
    NO_LATER_STOP,

    /** The **Ongoing Journey** ended while the vehicle was between **Stops**. */
    STILL_ON_BOARD,

    /** The part where the vehicle could not be seen does not fit its **Vehicle Trip**. */
    UNSEEN_PART_NOT_CONFIRMED,

    /** HSL's timetable does not know the vehicle's trip, so its **Stops** are unknown. */
    TRIP_UNKNOWN,

    /** Android marked the locations as fake. */
    FAKE_LOCATION,

    /** It is not known which vehicle it was, and the possible ones share no **Transit Location**. */
    NOTHING_SHARED,
}
