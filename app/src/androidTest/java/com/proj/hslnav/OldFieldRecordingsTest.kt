package com.proj.hslnav

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OldFieldRecordingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun onlyWhatTheRecorderLeftBehindIsDeleted() {
        val leftovers = listOf(
            File(context.getExternalFilesDir(null), "field-recordings/session.jsonl"),
            File(context.filesDir, "field-recordings/session.jsonl"),
            File(context.filesDir, "datastore/field_recorder.preferences_pb"),
            File(context.dataDir, "shared_prefs/hslnav_field_recorder.xml"),
        )
        val other = File(context.filesDir, "datastore/other.preferences_pb")
        (leftovers + other).forEach {
            it.parentFile?.mkdirs()
            it.writeText("data")
        }

        context.deleteOldFieldRecordings()
        // Every later start of the app has nothing left to delete.
        context.deleteOldFieldRecordings()

        leftovers.forEach { assertFalse("$it", it.exists()) }
        assertTrue(other.delete())
    }
}
