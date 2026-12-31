package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.rides.RideLimits
import com.proj.hslnav.core.location.LocationState

private const val GOOD_ACCURACY_METERS = 25f

internal fun LocationState.toStatus(): PlayerLocationStatus = when (this) {
    LocationState.PermissionRequired -> PlayerLocationStatus.PERMISSION_REQUIRED
    LocationState.ProviderDisabled -> PlayerLocationStatus.TURNED_OFF
    LocationState.Locating -> PlayerLocationStatus.LOCATING
    is LocationState.Fix ->
        if (hasPrecisePermission) PlayerLocationStatus.AVAILABLE else PlayerLocationStatus.APPROXIMATE_ONLY
}

/** Only a rough accuracy, because it is enough to see that the phone could not locate itself. */
internal fun LocationState.toQuality(journeyId: String) = DiagnosticEvent.LocationQuality(
    journeyId = journeyId,
    status = toStatus().name,
    accuracy = (this as? LocationState.Fix)?.accuracyMeters?.let { meters ->
        when {
            meters <= GOOD_ACCURACY_METERS -> "good"
            meters <= RideLimits.MAX_ACCURACY_METERS -> "usable"
            else -> "too_inaccurate"
        }
    },
)
