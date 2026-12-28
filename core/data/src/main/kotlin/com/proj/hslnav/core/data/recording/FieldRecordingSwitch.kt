package com.proj.hslnav.core.data.recording

import android.util.Log
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private const val CRASH_READ_TIMEOUT_MILLIS = 1_000L

/** Whether recording is on. Not known until [load] has read the setting from the disk. */
internal class FieldRecordingSwitch(
    private val read: suspend () -> Boolean,
    private val write: suspend (Boolean) -> Unit,
) {
    private val state = AtomicReference<Boolean?>(null)

    val isOn: Boolean get() = state.get() == true

    /** False while the setting is still unknown, so that the first events can wait for it. */
    val isOff: Boolean get() = state.get() == false

    fun set(isOn: Boolean) = state.set(isOn)

    /** A choice the player made in the meantime wins over the saved one. */
    suspend fun load(): Boolean {
        state.compareAndSet(null, read())
        return isOn
    }

    suspend fun save(isOn: Boolean) {
        try {
            write(isOn)
        } catch (failure: IOException) {
            Log.w("FieldRecorder", "The field recording setting could not be saved", failure)
        }
    }

    /** Only for a crash: the app is closing anyway, and nothing may be recorded while it is off. */
    @Suppress("ForbiddenMethodCall")
    fun loadBlocking(): Boolean {
        if (state.get() == null) {
            runBlocking { withTimeoutOrNull(CRASH_READ_TIMEOUT_MILLIS) { load() } }
        }
        return isOn
    }
}
