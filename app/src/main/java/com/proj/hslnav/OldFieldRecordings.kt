package com.proj.hslnav

import android.content.Context
import java.io.File

/**
 * Older versions recorded exact locations on the phone (removed in `JON-49`; see
 * `docs/adr/0006-diagnostics-with-consent.md`). Nothing in the app can show or delete those files
 * anymore, so they must not stay behind. This can be removed once nobody updates from version 0.0.3
 * or older anymore.
 */
internal fun Context.deleteOldFieldRecordings() {
    // The recorder used the private folder only while the external one was not available.
    listOfNotNull(getExternalFilesDir(null), filesDir).forEach { File(it, "field-recordings").deleteRecursively() }
    File(filesDir, "datastore/field_recorder.preferences_pb").delete()
    deleteSharedPreferences("hslnav_field_recorder")
}
