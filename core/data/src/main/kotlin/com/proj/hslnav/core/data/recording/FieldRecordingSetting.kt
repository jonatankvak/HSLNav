package com.proj.hslnav.core.data.recording

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.first

private const val STORE_NAME = "field_recorder"

/** Where versions up to 0.0.3 kept the setting. */
private const val OLD_PREFERENCES_NAME = "hslnav_field_recorder"
private val ENABLED = booleanPreferencesKey("field_recording_enabled")

private val Context.fieldRecorderStore: DataStore<Preferences> by preferencesDataStore(
    name = STORE_NAME,
    // The player may have turned recording off, so an unreadable setting never turns it on.
    corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(ENABLED to false) },
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, OLD_PREFERENCES_NAME)) },
)

/** Remembers whether the player wants field recording. It is on until they turn it off (ADR 0005). */
class FieldRecordingSetting @Inject constructor(@param:ApplicationContext private val context: Context) {
    internal suspend fun isEnabled(): Boolean = try {
        context.fieldRecorderStore.data.first()[ENABLED] ?: true
    } catch (_: IOException) {
        false
    }

    @Throws(IOException::class)
    internal suspend fun setEnabled(isEnabled: Boolean) {
        context.fieldRecorderStore.edit { it[ENABLED] = isEnabled }
    }
}
