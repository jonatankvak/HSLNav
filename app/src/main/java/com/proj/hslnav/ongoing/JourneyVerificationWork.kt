package com.proj.hslnav.ongoing

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Hands each [VerificationRequest] to WorkManager, which runs [VerifyOngoingJourneyWorker] also when
 * the app is closed or after a restart of the phone.
 */
class JourneyVerificationWork @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun enqueue(request: VerificationRequest) {
        val networkType = if (request.needsInternet) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
        WorkManager.getInstance(context).enqueueUniqueWork(
            request.attempt.workName,
            if (request.replacesWaiting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<VerifyOngoingJourneyWorker>()
                .setConstraints(Constraints(requiredNetworkType = networkType))
                .setInitialDelay(request.delayMillis, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, RETRY_MILLIS, TimeUnit.MILLISECONDS)
                .build(),
        )
    }

    fun cancel() {
        val workManager = WorkManager.getInstance(context)
        VerificationAttempt.entries.forEach { workManager.cancelUniqueWork(it.workName) }
    }

    private companion object {
        const val RETRY_MILLIS = 60_000L
    }
}
