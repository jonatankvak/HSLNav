package com.proj.hslnav.ongoing

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.proj.hslnav.core.data.ongoing.MAX_HOLD_MILLIS
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Finishes verifying the **Ongoing Journey** when the app is closed or the phone is offline, also
 * after a restart of the phone. Verifying needs the internet until the 24 hours are over, and
 * WorkManager cannot express that in one request, so there are two. The one that is left when the
 * other has verified the journey does nothing.
 */
class JourneyVerificationWork @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Schedules the work while [journey] still has to be verified, and cancels it otherwise. */
    fun sync(journey: OngoingJourney?, nowMillis: Long = System.currentTimeMillis()) {
        val workManager = WorkManager.getInstance(context)
        if (journey?.phase != OngoingJourneyPhase.VERIFYING) {
            workManager.cancelUniqueWork(ONLINE)
            workManager.cancelUniqueWork(LAST_ATTEMPT)
            return
        }
        // KEEP, because opening the app again must not restart the waiting time.
        workManager.enqueueUniqueWork(
            ONLINE,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<VerifyOngoingJourneyWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setInitialDelay(FALLBACK_DELAY_MILLIS, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MILLIS, TimeUnit.MILLISECONDS)
                .build(),
        )
        workManager.enqueueUniqueWork(
            LAST_ATTEMPT,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<VerifyOngoingJourneyWorker>()
                .setInitialDelay(remainingHoldMillis(journey, nowMillis), TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MILLIS, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    internal companion object {
        const val ONLINE = "verify_journey_online"
        const val LAST_ATTEMPT = "verify_journey_last_attempt"

        /** Usually the service or the open app verifies the journey before this. */
        const val FALLBACK_DELAY_MILLIS = 60_000L
        private const val RETRY_MILLIS = 60_000L

        fun remainingHoldMillis(journey: OngoingJourney, nowMillis: Long): Long {
            val finishedAt = journey.finishedAtEpochMillis ?: nowMillis
            return (finishedAt + MAX_HOLD_MILLIS - nowMillis).coerceIn(0L, MAX_HOLD_MILLIS)
        }
    }
}
