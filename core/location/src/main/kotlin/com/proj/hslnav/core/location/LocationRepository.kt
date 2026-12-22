package com.proj.hslnav.core.location

import kotlinx.coroutines.flow.Flow

interface LocationRepository {
    /**
     * Emits the current state on collection and then every change. Never fails, and only requests
     * device location updates while it is collected.
     */
    fun observeLocation(): Flow<LocationState>

    /**
     * Re-checks location access for active collectors and retries a failed provider. Call it after a
     * permission result and on resume, because Android does not announce permission changes.
     * Healthy updates are left undisturbed.
     */
    fun refresh()
}
