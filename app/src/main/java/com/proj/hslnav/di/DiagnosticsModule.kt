package com.proj.hslnav.di

import com.proj.hslnav.BuildConfig
import com.proj.hslnav.core.common.diagnostics.Diagnostics
import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.diagnostics.ConsentedDiagnostics
import com.proj.hslnav.diagnostics.DiagnosticsSink
import com.proj.hslnav.diagnostics.PostHogSink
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
