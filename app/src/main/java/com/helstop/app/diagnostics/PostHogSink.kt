package com.helstop.app.diagnostics

import android.content.Context
import com.helstop.app.BuildConfig
import com.helstop.app.OWN_CODE
import com.helstop.core.common.diagnostics.DiagnosticEvent
import com.helstop.core.data.privacy.DiagnosticsConsent
import com.posthog.PersonProfiles
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import com.posthog.internal.PostHogMemoryPreferences
import com.posthog.logs.PostHogLogSeverity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** The EU region, which stores the data in Germany. */
private const val HOST = "https://eu.i.posthog.com"

/** The only files the SDK does not let us move into [PostHogSink]'s own directory. */
private val SDK_PREFERENCES = listOf("posthog-exit-identity", "posthog-native-crash")

/**
 * Sends diagnostics to PostHog. The SDK is not even started before the player agrees, because it
 * stores files on the phone and contacts its server right away.
 */
@Singleton
internal class PostHogSink @Inject constructor(@param:ApplicationContext private val context: Context) :
    DiagnosticsSink {
    private var isStarted = false

    /** Everything that waits to be sent, in one place, so that [stop] can delete all of it. */
    private val directory: File get() = File(context.noBackupFilesDir, "diagnostics")

    override fun start(consent: DiagnosticsConsent.Granted) {
        if (isStarted) return
        PostHogAndroid.setup(context, createConfig(UUID.fromString(consent.installId)))
        isStarted = true
    }

    override fun stop() {
        if (isStarted) {
            PostHog.optOut()
            // Closing sends what is still waiting, so that has to be gone first.
            directory.deleteRecursively()
            PostHog.close()
            isStarted = false
        }
        directory.deleteRecursively()
        // The closing SDK can still write a time into these once more. The next start deletes that too.
        SDK_PREFERENCES.forEach(context::deleteSharedPreferences)
    }

    override fun recordConsent(consent: DiagnosticsConsent.Granted) {
        PostHog.capture(
            event = CONSENT_EVENT,
            properties = mapOf(
                CONSENT_NOTICE_VERSION to consent.noticeVersion,
                CONSENT_GIVEN_AT to Instant.ofEpochMilli(consent.grantedAtEpochMillis).toString(),
            ),
        )
    }

    override fun log(event: DiagnosticEvent) {
        val severity = if (event.isProblem) PostHogLogSeverity.WARN else PostHogLogSeverity.INFO
        PostHog.logger.log(event.name, severity, event.attributes)
    }

    override fun report(failure: Throwable) = PostHog.captureException(failure)

    private fun createConfig(installId: UUID) = PostHogAndroidConfig(
        projectToken = BuildConfig.POSTHOG_PROJECT_TOKEN,
        host = HOST,
        captureApplicationLifecycleEvents = false,
        captureDeepLinks = false,
        captureScreenViews = false,
        capturePushNotificationSubscriptions = false,
        capturePushNotificationOpened = false,
    ).apply {
        sessionReplay = false
        surveys = false
        preloadFeatureFlags = false
        sendFeatureFlagEvent = false
        setDefaultPersonProperties = false
        personProfiles = PersonProfiles.NEVER
        disableGeoIp = true
        // The app remembers the choice and the ID itself (DiagnosticsConsentRepository).
        persistOptOut = false
        cachePreferences = PostHogMemoryPreferences()
        getAnonymousId = { installId }

        legacyStoragePrefix = File(directory, "legacy").path
        storagePrefix = File(directory, "events").path
        replayStoragePrefix = File(directory, "replay").path
        logsStoragePrefix = File(directory, "logs").path
        aiStoragePrefix = File(directory, "ai").path

        errorTrackingConfig.autoCapture = true
        // The SDK only adds the application ID, which the packages of the other modules do not start with.
        errorTrackingConfig.inAppIncludes += OWN_CODE
        addBeforeSend { it.onlyDeclared() }

        logs.serviceName = "helstop-android"
        logs.serviceVersion = "${BuildConfig.VERSION_NAME}-${BuildConfig.VERSION_CODE}"
        logs.environment = if (BuildConfig.DEBUG) "debug" else "production"
    }
}
