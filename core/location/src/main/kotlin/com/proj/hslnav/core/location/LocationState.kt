package com.proj.hslnav.core.location

import com.proj.hslnav.core.model.GeoPoint

sealed interface LocationState {
    /** Neither approximate nor precise location access is granted. */
    data object PermissionRequired : LocationState

    /** Device location is switched off, or the location provider is missing or failing. */
    data object ProviderDisabled : LocationState

    /** Updates are requested and the first fix has not arrived yet. */
    data object Locating : LocationState

    /**
     * The most recent device position. It stays current while the signal is lost, so check
     * [timestampMillis] when freshness matters.
     *
     * @property accuracyMeters horizontal accuracy radius; around 2 km with approximate-only access.
     * @property timestampMillis when the fix was taken, in Unix epoch milliseconds.
     * @property hasPrecisePermission true when precise (`ACCESS_FINE_LOCATION`) access was granted.
     */
    data class Fix(
        val position: GeoPoint,
        val accuracyMeters: Float,
        val timestampMillis: Long,
        val hasPrecisePermission: Boolean = true,
    ) : LocationState
}
