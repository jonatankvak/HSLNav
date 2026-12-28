package com.proj.hslnav.core.data.recording

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.first

internal const val FIELD_RECORDER_STORE_NAME = "field_recorder"

/** Where versions up to 0.0.3 kept the setting. */
private const val OLD_PREFERENCES_NAME = "hslnav_field_recorder"
private val ENABLED = booleanPreferencesKey("field_recording_enabled")

/** The player may have turned recording off, so an unreadable setting never turns it on. */
internal val offWhenDamaged = ReplaceFileCorruptionHandler { preferencesOf(ENABLED to false) }

internal fun fieldRecorderMigrations(context: Context): List<DataMigration<Preferences>> =
    listOf(SharedPreferencesMigration(context, OLD_PREFERENCES_NAME))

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

/** One store for the whole process, because a DataStore file may only be open once at a time. */
internal val Context.fieldRecorderStore: DataStore<Preferences> by preferencesDataStore(
    name = FIELD_RECORDER_STORE_NAME,
    corruptionHandler = offWhenDamaged,
    produceMigrations = ::fieldRecorderMigrations,
)
