package com.proj.hslnav.core.data.privacy

import kotlinx.coroutines.flow.Flow

/**
 * The version of the privacy notice the player reads before agreeing. Raise it whenever the notice
 * starts to cover other data, another purpose or another recipient. Players who agreed to an older
 * version are then asked again, and nothing is sent until they answer.
 */
const val DIAGNOSTICS_NOTICE_VERSION = 1

/** Whether the player lets the app send diagnostics (`docs/adr/0006-diagnostics-with-consent.md`). */
sealed interface DiagnosticsConsent {
    /** This build has nowhere to send diagnostics, or the choice cannot be read. Nothing is sent. */
    data object Unavailable : DiagnosticsConsent

    /** Nothing is sent, and the player should be asked. */
    data object NotAsked : DiagnosticsConsent

    /**
     * @property installId the last random ID, so the player can still ask to delete older data.
     * @property isSaved false when an earlier yes is still on the disk, and counts again after a restart.
     */
    data class Declined(val installId: String?, val isSaved: Boolean = true) : DiagnosticsConsent

    /** @property installId a random ID that belongs to this installation only. */
    data class Granted(
        val installId: String,
        val noticeVersion: Int,
        val grantedAtEpochMillis: Long,
    ) : DiagnosticsConsent
}

/** Who is responsible for diagnostics data. Blank when this build cannot send any. */
data class DataController(val name: String, val email: String) {
    val isKnown: Boolean get() = name.isNotBlank() && email.isNotBlank()
}

interface DiagnosticsConsentRepository {
    val controller: DataController

    val consent: Flow<DiagnosticsConsent>

    /**
     * Saves the player's answer. A yes counts only once it is saved. A no counts at once, even when it
     * could not be saved ([DiagnosticsConsent.Declined.isSaved]).
     */
    suspend fun setGranted(isGranted: Boolean): Result<Unit>
}
