package com.proj.hslnav.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.proj.hslnav.core.data.DeviceClock
import com.proj.hslnav.core.data.privacy.DataController
import com.proj.hslnav.core.data.privacy.DefaultDiagnosticsConsentRepository
import com.proj.hslnav.core.data.privacy.DiagnosticsConsentRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** A damaged file counts as no answer: nothing is sent and the player is asked again. */
private val Context.diagnosticsConsentStore: DataStore<Preferences> by preferencesDataStore(
    name = "diagnostics_consent",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Module
@InstallIn(SingletonComponent::class)
internal object PrivacyModule {
    @Provides
    @Singleton
    fun provideDiagnosticsConsentRepository(
        @ApplicationContext context: Context,
        controller: DataController,
        clock: DeviceClock,
    ): DiagnosticsConsentRepository =
        DefaultDiagnosticsConsentRepository(context.diagnosticsConsentStore, controller, clock)
}
