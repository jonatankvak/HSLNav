package com.proj.hslnav.core.data.recording

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

internal const val FIELD_RECORDER_STORE_NAME = "field_recorder"

/** Where versions up to 0.0.3 kept the setting. */
private const val OLD_PREFERENCES_NAME = "hslnav_field_recorder"
private val ENABLED = booleanPreferencesKey("field_recording_enabled")

/** Remembers whether the player wants field recording. It is on until they turn it off (ADR 0005). */
internal interface FieldRecordingSetting {
    suspend fun isEnabled(): Boolean

    @Throws(IOException::class)
    suspend fun setEnabled(isEnabled: Boolean)
}

internal class DataStoreFieldRecordingSetting(private val store: DataStore<Preferences>) : FieldRecordingSetting {
    override suspend fun isEnabled(): Boolean = try {
        store.data.first()[ENABLED] ?: true
    } catch (_: IOException) {
        false
    }

    override suspend fun setEnabled(isEnabled: Boolean) {
        store.edit { it[ENABLED] = isEnabled }
    }
}

/** The file may only be open once at a time, so the app must keep a single store. */
internal fun createFieldRecorderStore(context: Context, scope: CoroutineScope): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        // The player may have turned recording off, so an unreadable setting never turns it on.
        corruptionHandler = ReplaceFileCorruptionHandler { preferencesOf(ENABLED to false) },
        migrations = listOf(SharedPreferencesMigration(context, OLD_PREFERENCES_NAME)),
        scope = scope,
        produceFile = { context.preferencesDataStoreFile(FIELD_RECORDER_STORE_NAME) },
    )
