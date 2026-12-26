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

    /** Vehicles report about once a second. Longer gaps are not bridged with a guessed position. */
    const val MAX_SIGHTING_GAP_MILLIS = 20_000L
    const val MAX_SIGHTING_AGE_MILLIS = 10_000L

    /** One stray fix must not end a ride. */
    const val FIXES_TO_SEPARATE = 2
    const val MAX_SEEN_SEPARATION_MILLIS = 45_000L
    const val MIN_SHARED_MOVEMENT_METERS = 150

    /** How long an unseen vehicle can still be the current one. */
    const val ONGOING_TIMEOUT_MILLIS = 120_000L

    const val VEHICLE_AT_STOP_METERS = 50
    const val STOP_RADIUS_METERS = 75
    const val EXIT_RADIUS_METERS = 150

    /** Faster than this around the exit means the player drove on. */
    const val MAX_ON_FOOT_SPEED = 4.0
    const val ON_FOOT_MILLIS = 25_000L
    const val STANDING_MILLIS = 10_000L
    const val MAX_STANDING_SPEED = 3.0
    const val ON_FOOT_WINDOW_MILLIS = 45_000L

    /** Slower than this between two stops could be walking. */
    const val MIN_VEHICLE_SPEED = 2.5
    const val MAX_UNSEEN_STOPS = 3
    const val MAX_DWELL_MILLIS = 120_000L

    /** Arrivals first seen after a longer silence have no known time. */
    const val MAX_ARRIVAL_GAP_MILLIS = 60_000L

    /** A vehicle can run its route again after this long. */
    const val MAX_UNKNOWN_TRIP_GAP_MILLIS = 10 * 60_000L

    /** No location for this long means the phone was indoors or underground. */
    const val MIN_GAP_MILLIS = 60_000L
    const val MAX_WAIT_MILLIS = 15 * 60_000L
    const val MAX_WALK_OUT_MILLIS = 10 * 60_000L

    /** Vehicle and phone clocks, and the time it takes to get off. */
    const val EARLY_TOLERANCE_MILLIS = 30_000L
    const val LATE_TOLERANCE_MILLIS = 120_000L

    /** Entrances can be this far from the platform. */
    const val METRO_STATION_RADIUS_METERS = 250

    /** Getting this much nearer to a station within this time means walking past it. */
    const val PASSING_MILLIS = 60_000L
    const val PASSING_METERS = 50

    const val SAME_TIME_MILLIS = 30_000L

    const val TRAVEL_WINDOW_MILLIS = 30_000L
    const val MIN_TRAVEL_SPEED = 4.0
    const val MAX_TRAVEL_PAUSE_MILLIS = 120_000L
    const val MIN_TRAVEL_METERS = 500

    /** Trains are longer than trams and buses, and only their front reports a position. */
    fun togetherMeters(mode: TransitMode): Int = when (mode) {
        TransitMode.METRO, TransitMode.COMMUTER_RAIL -> 150
        else -> 60
    }
}
