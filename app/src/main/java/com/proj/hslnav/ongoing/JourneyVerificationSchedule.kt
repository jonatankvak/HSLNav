package com.proj.hslnav.ongoing

import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase

/**
 * The two times a finished **Ongoing Journey** is verified in the background. Verifying needs the
 * internet until the 24 hours are over, and WorkManager cannot express that in one request. When one
 * has verified the journey, the other finds nothing to do.
 *
 * @property workName saved by WorkManager, so a new name would leave the old work behind.
 */
enum class VerificationAttempt(val workName: String) {
    ONLINE("verify_journey_online"),
    LAST_ATTEMPT("verify_journey_last_attempt"),
}

/** @property replacesWaiting false when a request that already waits must keep its waiting time. */
data class VerificationRequest(
    val attempt: VerificationAttempt,
    val delayMillis: Long,
    val needsInternet: Boolean,
    val replacesWaiting: Boolean,
)

/** Usually the service or the open app verifies the journey before this. */
private const val FALLBACK_DELAY_MILLIS = 60_000L

internal fun OngoingJourneyPhase.Verifying.verificationRequests(nowMillis: Long): List<VerificationRequest> = listOf(
    VerificationRequest(
        attempt = VerificationAttempt.ONLINE,
        delayMillis = FALLBACK_DELAY_MILLIS,
        needsInternet = true,
        // Opening the app again must not restart the waiting time.
        replacesWaiting = false,
    ),
    VerificationRequest(
        attempt = VerificationAttempt.LAST_ATTEMPT,
        delayMillis = remainingHoldMillis(nowMillis),
        needsInternet = false,
        replacesWaiting = true,
    ),
)

/** Never longer than the hold, also when the phone's clock was moved back. */
private fun OngoingJourneyPhase.Verifying.remainingHoldMillis(nowMillis: Long): Long =
    (finishedAtEpochMillis + MAX_HOLD_MILLIS - nowMillis).coerceIn(0L, MAX_HOLD_MILLIS)
