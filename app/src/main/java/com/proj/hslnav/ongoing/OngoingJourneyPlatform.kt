package com.proj.hslnav.ongoing

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * What [OngoingJourneyCoordinator] needs from Android. It does as it is told and remembers nothing:
 * the coordinator decides when an alert changes and when to verify.
 */
interface OngoingJourneyPlatform {
    fun hasLocationAccess(): Boolean

    fun startTrackingHost()

    fun showOngoing(journey: OngoingJourney)

    fun showQuestion(alert: QuestionAlert)

    /** Whether the question on the screen is one with [QuestionAlert.isLastTime]. */
    fun isLastTimeQuestionOnScreen(): Boolean

    fun showReveal(journey: OngoingJourney)

    /** Tells the player that opening the app continues the **Ongoing Journey**. */
    fun showPaused()

    fun clear(alert: OngoingJourneyAlert)

    fun enqueueVerification(request: VerificationRequest)

    /** Cancels every [VerificationAttempt]. */
    fun cancelVerification()
}

internal class AndroidOngoingJourneyPlatform @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val notifications: OngoingJourneyNotifications,
) : OngoingJourneyPlatform {
    override fun hasLocationAccess(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    override fun startTrackingHost() = OngoingJourneyService.start(context)

    override fun showOngoing(journey: OngoingJourney) = notifications.showOngoing(journey)

    override fun showQuestion(alert: QuestionAlert) = notifications.showQuestion(alert)

    override fun isLastTimeQuestionOnScreen(): Boolean = notifications.isLastTimeQuestionOnScreen()

    override fun showReveal(journey: OngoingJourney) = notifications.showReveal(journey)

    override fun showPaused() = notifications.showPaused()

    override fun clear(alert: OngoingJourneyAlert) = notifications.clear(alert)

    /** WorkManager runs [VerifyOngoingJourneyWorker] also when the app is closed or after a restart of the phone. */
    override fun enqueueVerification(request: VerificationRequest) {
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

    override fun cancelVerification() {
        val workManager = WorkManager.getInstance(context)
        VerificationAttempt.entries.forEach { workManager.cancelUniqueWork(it.workName) }
    }

    private companion object {
        const val RETRY_MILLIS = 60_000L
    }
}
