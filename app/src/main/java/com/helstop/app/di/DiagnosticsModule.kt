package com.helstop.app.di

import com.helstop.app.BuildConfig
import com.helstop.app.diagnostics.ConsentedDiagnostics
import com.helstop.app.diagnostics.DiagnosticsSink
import com.helstop.app.diagnostics.PostHogSink
import com.helstop.core.common.diagnostics.Diagnostics
import com.helstop.core.data.privacy.DataController
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DiagnosticsModule {
    @Binds
    abstract fun bindDiagnostics(implementation: ConsentedDiagnostics): Diagnostics

    @Binds
    abstract fun bindDiagnosticsSink(implementation: PostHogSink): DiagnosticsSink
}

/** Separate, so that instrumented tests can replace it and open the app without the question. */
@Module
@InstallIn(SingletonComponent::class)
object DataControllerModule {
    /** Consent is only valid when the player knows who asks, so without a name nothing is sent. */
    @Provides
    fun provideDataController(): DataController =
        if (BuildConfig.POSTHOG_PROJECT_TOKEN.isBlank()) {
            DataController(name = "", email = "")
        } else {
            DataController(BuildConfig.PRIVACY_CONTROLLER_NAME, BuildConfig.PRIVACY_CONTACT_EMAIL)
        }
}
