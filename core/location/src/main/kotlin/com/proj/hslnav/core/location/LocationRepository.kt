package com.proj.hslnav.core.location

import kotlinx.coroutines.flow.Flow

interface LocationRepository {
    /**
     * Emits the current state on collection, then new fixes and provider failures as they happen.
     * Permission changes are picked up on [refresh]. Turning device location on or off may be
     * reported without it. Never fails, and only requests device location updates while it is
     * collected.
     */
    fun observeLocation(): Flow<LocationState>

    /**
     * Re-checks location access and updates active collectors when permission, precision, or
     * provider state changed, or after a client failure. An already-healthy stream is left running
     * undisturbed. Call it after a permission result and on resume.
     * The last fix stays current until a new one arrives or location becomes unavailable.
     */
    fun refresh()

    /** True when precise (`ACCESS_FINE_LOCATION`) access is currently granted. */
    fun hasPrecisePermission(): Boolean
}
