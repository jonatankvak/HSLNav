@file:Suppress("ForbiddenImport") // JON-74 replaces this with WorkManager.

package com.proj.hslnav.ongoing

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.core.content.getSystemService
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Verifies a finished **Ongoing Journey** once the phone is online, or when its 24 hours are over. */
@SuppressLint("SpecifyJobSchedulerIdRange")
@AndroidEntryPoint
class VerifyOngoingJourneyJob : JobService() {
    @Inject lateinit var tracker: OngoingJourneyTracker

    @Inject lateinit var repository: OngoingJourneyRepository

    @Inject lateinit var notifications: OngoingJourneyNotifications

    @Inject lateinit var foregroundState: AppForegroundState

    @Suppress("ForbiddenMethodCall") // JON-74 replaces this with WorkManager.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work?.cancel()
        work = scope.launch {
            tracker.verify()
            val journey = repository.state.value.journeyOrNull
            notifications.syncAlerts(journey, foregroundState.isInForeground)
            val isWaiting = journey?.phase == OngoingJourneyPhase.VERIFYING
            jobFinished(params, isWaiting)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        work = null
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 1
        internal const val MAX_WAIT_MILLIS = 24 * 60 * 60_000L
        internal const val FALLBACK_DELAY_MILLIS = 60_000L
        private const val RETRY_MILLIS = 60_000L

        internal fun remainingWaitMillis(
            finishedAtEpochMillis: Long?,
            nowMillis: Long = System.currentTimeMillis(),
        ): Long = if (finishedAtEpochMillis == null) {
            MAX_WAIT_MILLIS
        } else {
            (finishedAtEpochMillis + MAX_WAIT_MILLIS - nowMillis).coerceIn(0L, MAX_WAIT_MILLIS)
        }

        fun schedule(
            context: Context,
            finishedAtEpochMillis: Long? = null,
            delayMillis: Long = 0L,
            nowMillis: Long = System.currentTimeMillis(),
        ) {
            val deadlineMillis = remainingWaitMillis(finishedAtEpochMillis, nowMillis)
            val clampedDelayMillis = delayMillis.coerceIn(0L, deadlineMillis)
            val builder = JobInfo.Builder(JOB_ID, ComponentName(context, VerifyOngoingJourneyJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(deadlineMillis)
                .setBackoffCriteria(RETRY_MILLIS, JobInfo.BACKOFF_POLICY_LINEAR)
            if (clampedDelayMillis > 0L && clampedDelayMillis < deadlineMillis) {
                builder.setMinimumLatency(clampedDelayMillis)
            }
            context.getSystemService<JobScheduler>()?.schedule(builder.build())
        }

        fun cancel(context: Context) {
            context.getSystemService<JobScheduler>()?.cancel(JOB_ID)
        }
    }
}
