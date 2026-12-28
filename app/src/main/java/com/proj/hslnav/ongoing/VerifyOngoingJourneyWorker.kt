package com.proj.hslnav.ongoing

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Verifies a finished **Ongoing Journey** while the app may be closed. See [JourneyVerificationWork]. */
@HiltWorker
class VerifyOngoingJourneyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tracker: OngoingJourneyTracker,
    private val repository: OngoingJourneyRepository,
    private val notifications: OngoingJourneyNotifications,
    private val foregroundState: AppForegroundState,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        tracker.load()
        // Otherwise work that is left over would show the same result again.
        if (!isVerifying()) return Result.success()
        try {
            tracker.verify()
        } finally {
            // Also when WorkManager stops this right after the result was saved.
            notifications.syncAlerts(repository.state.value.journeyOrNull, foregroundState.isInForeground)
        }
        return if (isVerifying()) Result.retry() else Result.success()
    }

    private fun isVerifying(): Boolean =
        repository.state.value.journeyOrNull?.phase == OngoingJourneyPhase.VERIFYING
}
