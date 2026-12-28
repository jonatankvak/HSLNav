package com.proj.hslnav.core.data.recording

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldRecordingSettingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val storeFile = context.preferencesDataStoreFile(FIELD_RECORDER_STORE_NAME)

    @Before
    @After
    fun deleteSettings() {
        storeFile.delete()
        context.deleteSharedPreferences("hslnav_field_recorder")
    }

    @Test
    fun isOnUntilThePlayerTurnsItOff() {
        assertTrue(withSetting { isEnabled() })
        withSetting { setEnabled(false) }
        assertFalse(withSetting { isEnabled() })
    }

    @Test
    fun staysOffWhenItWasTurnedOffInAnOlderVersion() {
        context.getSharedPreferences("hslnav_field_recorder", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("field_recording_enabled", false)
            .commit()

        assertFalse(withSetting { isEnabled() })
        assertFalse("Must also hold at the next app start", withSetting { isEnabled() })
    }

    @Test
    fun isOffWhenTheFileIsDamaged() {
        storeFile.parentFile?.mkdirs()
        storeFile.writeBytes(byteArrayOf(0x7F, 0x12, 0x55, 0x01))

        assertFalse(withSetting { isEnabled() })
    }

    /** Opens the setting like one run of the app, and closes the file again. */
    private fun <T> withSetting(block: suspend FieldRecordingSetting.() -> T): T = runBlocking {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(
            corruptionHandler = offWhenDamaged,
            migrations = fieldRecorderMigrations(context),
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { storeFile },
        )
        try {
            DataStoreFieldRecordingSetting(store).block()
        } finally {
            job.cancelAndJoin()
        }
    }
}
