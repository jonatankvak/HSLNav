package com.proj.hslnav.core.data.privacy

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.proj.hslnav.core.data.DeviceClock
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** EU guidance recommends asking again from time to time, so an old answer does not last forever. */
internal const val CONSENT_VALID_MILLIS = 365 * 24 * 60 * 60_000L

private val IS_GRANTED = booleanPreferencesKey("is_granted")
private val ANSWERED_AT = longPreferencesKey("answered_at_epoch_millis")
private val NOTICE_VERSION = intPreferencesKey("notice_version")
private val INSTALL_ID = stringPreferencesKey("install_id")

/** The saved answer is also the proof of what the player agreed to, and when (GDPR Article 7). */
internal class DefaultDiagnosticsConsentRepository(
    private val store: DataStore<Preferences>,
    override val controller: DataController,
    private val clock: DeviceClock,
) : DiagnosticsConsentRepository {
    /** A no counts at once, also while the saved answer is still a yes because the disk failed. */
    private val withdrawal = MutableStateFlow(Withdrawal.NONE)
    private val answering = Mutex()

    override val consent: Flow<DiagnosticsConsent> =
        if (controller.isKnown) {
            store.data
                .map { it.toConsent(clock.nowMillis()) }
                .catch { failure ->
                    if (failure is IOException) emit(DiagnosticsConsent.Unavailable) else throw failure
                }
                .combine(withdrawal) { saved, withdrawal ->
                    if (withdrawal != Withdrawal.NONE && saved is DiagnosticsConsent.Granted) {
                        DiagnosticsConsent.Declined(saved.installId, isSaved = withdrawal != Withdrawal.UNSAVED)
                    } else {
                        saved
                    }
                }
                .distinctUntilChanged()
        } else {
            flowOf(DiagnosticsConsent.Unavailable)
        }

    override suspend fun setGranted(isGranted: Boolean): Result<Unit> = answering.withLock {
        if (!isGranted) withdrawal.value = Withdrawal.MADE
        save(isGranted)
            .onSuccess { if (isGranted) withdrawal.value = Withdrawal.NONE }
            .onFailure { if (!isGranted) withdrawal.value = Withdrawal.UNSAVED }
    }

    private suspend fun save(isGranted: Boolean): Result<Unit> = try {
        store.edit { saved ->
            saved[IS_GRANTED] = isGranted
            saved[ANSWERED_AT] = clock.nowMillis()
            saved[NOTICE_VERSION] = DIAGNOSTICS_NOTICE_VERSION
            // Created only once the player agrees, because the ID itself is personal data.
            if (isGranted && saved[INSTALL_ID] == null) saved[INSTALL_ID] = UUID.randomUUID().toString()
        }
        Result.success(Unit)
    } catch (failure: IOException) {
        Result.failure(failure)
    }
}

/** What the player did since the app started. */
private enum class Withdrawal { NONE, MADE, UNSAVED }

private fun Preferences.toConsent(nowMillis: Long): DiagnosticsConsent {
    val installId = this[INSTALL_ID]
    val noticeVersion = this[NOTICE_VERSION]
    val answeredAt = this[ANSWERED_AT]
    return when {
        this[IS_GRANTED] == false -> DiagnosticsConsent.Declined(installId)
        this[IS_GRANTED] == null || installId == null || answeredAt == null -> DiagnosticsConsent.NotAsked
        noticeVersion != DIAGNOSTICS_NOTICE_VERSION -> DiagnosticsConsent.NotAsked
        nowMillis - answeredAt >= CONSENT_VALID_MILLIS -> DiagnosticsConsent.NotAsked
        else -> DiagnosticsConsent.Granted(installId, noticeVersion, answeredAt)
    }
}
