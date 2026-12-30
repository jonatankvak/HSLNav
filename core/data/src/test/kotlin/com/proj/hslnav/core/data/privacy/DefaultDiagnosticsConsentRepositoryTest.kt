package com.proj.hslnav.core.data.privacy

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import com.proj.hslnav.core.testing.fakes.FakeClock
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultDiagnosticsConsentRepositoryTest {
    private val store = InMemoryStore()
    private var now = 1_000L

    @Test
    fun nothingIsAllowedBeforeThePlayerAnswers() = runTest {
        assertEquals(DiagnosticsConsent.NotAsked, open().consent.first())
    }

    @Test
    fun yesIsRememberedWithItsProof() = runTest {
        open().setGranted(true).getOrThrow()

        val consent = open().consent.first() as DiagnosticsConsent.Granted
        assertEquals(DIAGNOSTICS_NOTICE_VERSION, consent.noticeVersion)
        assertEquals(1_000L, consent.grantedAtEpochMillis)
    }

    @Test
    fun noCreatesNoIdAndIsNotAskedAgain() = runTest {
        open().setGranted(false).getOrThrow()
        now += CONSENT_VALID_MILLIS * 3

        assertEquals(DiagnosticsConsent.Declined(installId = null), open().consent.first())
    }

    @Test
    fun turningItOffKeepsTheIdSoThatOldReportsCanBeDeleted() = runTest {
        open().setGranted(true).getOrThrow()
        val installId = (open().consent.first() as DiagnosticsConsent.Granted).installId
        open().setGranted(false).getOrThrow()

        assertNotNull(installId)
        assertEquals(DiagnosticsConsent.Declined(installId), open().consent.first())
    }

    @Test
    fun yesLastsAYear() = runTest {
        open().setGranted(true).getOrThrow()

        now += CONSENT_VALID_MILLIS - 1
        assertTrue(open().consent.first() is DiagnosticsConsent.Granted)
        now += 1
        assertEquals(DiagnosticsConsent.NotAsked, open().consent.first())
    }

    @Test
    fun yesToAnotherNoticeDoesNotCount() = runTest {
        open().setGranted(true).getOrThrow()
        store.edit { it[intPreferencesKey("notice_version")] = DIAGNOSTICS_NOTICE_VERSION - 1 }

        assertEquals(DiagnosticsConsent.NotAsked, open().consent.first())
    }

    @Test
    fun withoutAKnownControllerNothingIsAllowed() = runTest {
        open().setGranted(true).getOrThrow()

        listOf(DataController("", ""), DataController("Name", ""), DataController(" ", "mail")).forEach {
            assertEquals(DiagnosticsConsent.Unavailable, open(it).consent.first())
        }
    }

    @Test
    fun aBrokenDiskAllowsNothingAndReportsTheFailedSave() = runTest {
        open().setGranted(true).getOrThrow()
        store.isBroken = true

        assertEquals(DiagnosticsConsent.Unavailable, open().consent.first())
        assertTrue(open().setGranted(false).isFailure)
    }

    @Test
    fun aNoCountsAtOnceEvenWhenItCannotBeSaved() = runTest {
        val repository = open()
        repository.setGranted(true).getOrThrow()
        val granted = repository.consent.first() as DiagnosticsConsent.Granted
        val seen = mutableListOf<DiagnosticsConsent>()
        backgroundScope.launch { repository.consent.toList(seen) }
        runCurrent()

        store.isBroken = true
        assertTrue(repository.setGranted(false).isFailure)
        runCurrent()
        val declined = DiagnosticsConsent.Declined(granted.installId, isSaved = false)
        assertEquals(granted, seen.first())
        assertTrue("$seen", seen.drop(1).all { it is DiagnosticsConsent.Declined })
        assertEquals(declined, seen.last())

        assertTrue(repository.setGranted(true).isFailure)
        runCurrent()
        assertEquals("a yes that was not saved does not count", declined, seen.last())

        store.isBroken = false
        repository.setGranted(false).getOrThrow()
        runCurrent()
        assertEquals(declined.copy(isSaved = true), seen.last())
        repository.setGranted(true).getOrThrow()
        runCurrent()
        assertTrue(seen.last() is DiagnosticsConsent.Granted)
    }

    /** Like the next start of the app: the same file, read again. */
    private fun open(controller: DataController = DataController("Name", "mail@example.com")) =
        DefaultDiagnosticsConsentRepository(store, controller, FakeClock { now })

    private class InMemoryStore : DataStore<Preferences> {
        private val saved = MutableStateFlow(emptyPreferences())
        var isBroken = false

        override val data: Flow<Preferences> = flow {
            failIfBroken()
            saved.collect { emit(it) }
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            failIfBroken()
            return transform(saved.value).also { saved.value = it }
        }

        private fun failIfBroken() {
            if (isBroken) throw IOException("disk")
        }
    }
}
