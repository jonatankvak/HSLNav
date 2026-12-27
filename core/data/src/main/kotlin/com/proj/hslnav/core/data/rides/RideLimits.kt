package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.TransitMode

/**
 * The limits used for matching. They are estimates from vehicle lengths, typical speeds and the
 * 5-second location interval, and stay provisional until they are checked on real **Rides**.
 */
internal object RideLimits {
    /** Fixes less accurate than this cannot tell one street from the next. */
    const val MAX_ACCURACY_METERS = 100f
    const val MAX_ACCURACY_ALLOWANCE_METERS = 50

    /** Stale Wi-Fi and cell locations in tunnels claim 40 to 100 meters, but can be kilometers off. */
    const val MAX_TRUSTED_ACCURACY_METERS = 30f

    /** Vehicles report about once a second. Longer gaps are not bridged with a guessed position. */
    const val MAX_SIGHTING_GAP_MILLIS = 20_000L
    const val MAX_SIGHTING_AGE_MILLIS = 10_000L

    /** One stray fix must not end a ride. */
    const val FIXES_TO_SEPARATE = 2
    const val MAX_SEEN_SEPARATION_MILLIS = 45_000L

    /** Some city stops are only 150 meters apart. */
    const val MIN_SHARED_MOVEMENT_METERS = 100

    /** Two parts next to the same vehicle this close in time are one ride with a few bad fixes. */
    const val MAX_STRAY_MILLIS = 30_000L

    /** Faster than running. Over a longer time, a red light would hide the speed of a short ride. */
    const val MIN_RIDE_SPEED = 4.4
    const val RIDE_SPEED_MILLIS = 20_000L

    /** How long an unseen vehicle can still be the current one. */
    const val ONGOING_TIMEOUT_MILLIS = 120_000L

    const val VEHICLE_AT_STOP_METERS = 50

    /** Trains report the stop they are at from hundreds of meters away. */
    const val MAX_REPORTED_STOP_METERS = 150
    const val STOP_RADIUS_METERS = 75
    const val EXIT_RADIUS_METERS = 150

    /** While the vehicle halts, someone on board or at the stop walks at most. */
    const val VEHICLE_HALTS_METERS = 10
    const val MAX_SPEED_WHILE_HALTED = 2.0

    /** One comparison can be off because of noise. */
    const val MIN_HALTS_TO_JUDGE = 2

    /** Without vehicle reports, a player still on the trip's way is on board for this long. */
    const val UNSEEN_ONGOING_MILLIS = 5 * 60_000L

    /** Faster than this around the exit means the player drove on. */
    const val MAX_ON_FOOT_SPEED = 4.0
    const val ON_FOOT_MILLIS = 25_000L
    const val STANDING_MILLIS = 10_000L
    const val MAX_STANDING_SPEED = 3.0
    const val ON_FOOT_WINDOW_MILLIS = 45_000L

    /** Slower than this between two stops could be walking. */
    const val MIN_VEHICLE_SPEED = 2.5
    const val WALKING_SPEED = 1.7
    const val MAX_UNSEEN_STOPS = 3
    const val MAX_DWELL_MILLIS = 120_000L

    /** Arrivals first seen after a longer silence have no known time. */
    const val MAX_ARRIVAL_GAP_MILLIS = 60_000L

    /** A vehicle can run its route again after this long. */
    const val MAX_UNKNOWN_TRIP_GAP_MILLIS = 10 * 60_000L

    /** No location for this long means the phone was indoors or underground. */
    const val MIN_GAP_MILLIS = 60_000L

    /** Long enough without a location for the player to have got on or off meanwhile. */
    const val SHORT_GAP_MILLIS = 20_000L
    const val MAX_WAIT_MILLIS = 15 * 60_000L
    const val MAX_WALK_OUT_MILLIS = 10 * 60_000L
    const val MAX_STREET_WALK_OUT_MILLIS = 3 * 60_000L

    /** Coming back this close to a later stop suggests staying on the vehicle. */
    const val SAME_LINE_METERS = 500

    /** Vehicle and phone clocks, and the time it takes to get off. */
    const val EARLY_TOLERANCE_MILLIS = 30_000L
    const val LATE_TOLERANCE_MILLIS = 120_000L

    /** Entrances can be this far from the platform. */
    const val METRO_STATION_RADIUS_METERS = 250

    /** Moving this far along the line within this time means walking past the station. */
    const val PASSING_MILLIS = 60_000L
    const val PASSING_METERS = 50

    /** Faster than any Metro train, so the phone was wrong about one of the two places. */
    const val MAX_METRO_SPEED = 25.0

    const val SAME_TIME_MILLIS = 30_000L

    const val TRAVEL_WINDOW_MILLIS = 30_000L
    const val MIN_TRAVEL_SPEED = 4.0
    const val MAX_TRAVEL_PAUSE_MILLIS = 120_000L
    const val MIN_TRAVEL_METERS = 500

    /** Platforms are longer than tram and bus stops. */
    fun stopRadiusMeters(mode: TransitMode): Int = when (mode) {
        TransitMode.METRO, TransitMode.COMMUTER_RAIL -> EXIT_RADIUS_METERS
        else -> STOP_RADIUS_METERS
    }

    /** Trains are longer than trams and buses, and only their front reports a position. */
    fun togetherMeters(mode: TransitMode): Int = when (mode) {
        TransitMode.METRO -> 150
        TransitMode.COMMUTER_RAIL -> 200
        else -> 60
    }
}
