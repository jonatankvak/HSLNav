package com.proj.hslnav.ongoing

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Verifies a finished **Ongoing Journey** while the app may be closed. See [JourneyVerificationWork]. */
@HiltWorker
class VerifyOngoingJourneyWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val coordinator: OngoingJourneyCoordinator,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (coordinator.verifyInBackground()) Result.retry() else Result.success()
}
