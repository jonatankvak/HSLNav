package com.proj.hslnav.core.location

import kotlinx.coroutines.flow.Flow

interface LocationRepository {
    /**
     * Emits the current state on collection, then new fixes and provider failures as they happen.
     * Permission and location-setting changes are picked up on [refresh]. Never fails, and only
     * requests device location updates while it is collected.
     */
    fun observeLocation(): Flow<LocationState>

    /**
     * Re-checks location access and restarts updates for active collectors. Call it after a
     * permission result and on every resume, because access changes are not observed.
     * The last fix stays current until a new one arrives or location becomes unavailable.
     */
    fun refresh()
}
