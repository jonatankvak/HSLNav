package com.proj.hslnav.diagnostics

import com.proj.hslnav.core.common.diagnostics.DiagnosticEvent
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.testing.fakes.FakeDiagnosticsConsentRepository
import com.proj.hslnav.core.testing.fakes.FakeDiagnosticsConsentRepository.Companion.SAMPLE_CONSENT
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConsentedDiagnosticsTest {
    private val sink = RecordingSink()
    private val consents = FakeDiagnosticsConsentRepository()

    @Test
    fun nothingHappensUntilThePlayerAgrees_andEarlierEventsAreForgotten() = runTest {
        val diagnostics = follow()
        diagnostics.log(started("before"))
        runCurrent()
        assertEquals(listOf("stop"), sink.calls)

        consents.setGranted(true)
        runCurrent()
        diagnostics.log(started("after"))
        diagnostics.report(IllegalStateException("broken"))
        runCurrent()
        assertEquals(listOf("stop", "start", "consent", "log after", "report broken"), sink.calls)
    }

    @Test
    fun nothingIsSentAfterThePlayerTurnsItOff() = runTest {
        consents.consent.value = SAMPLE_CONSENT
        val diagnostics = follow()
        diagnostics.log(started("on"))
        runCurrent()

        consents.setGranted(false)
        diagnostics.log(started("same moment"))
        runCurrent()
        diagnostics.log(started("off"))
        runCurrent()
        consents.setGranted(true)
        runCurrent()

        assertEquals(listOf("start", "log on", "stop", "start", "consent"), sink.calls)
    }

    @Test
    fun whatHappensWhileTheChoiceIsStillReadIsKept() = runTest {
        consents.consent.value = SAMPLE_CONSENT
        val diagnostics = ConsentedDiagnostics(sink, consents, StandardTestDispatcher(testScheduler))
        diagnostics.log(started("early"))
        backgroundScope.launch { diagnostics.followConsent() }
        runCurrent()

        assertEquals("consent was already recorded earlier", listOf("start", "log early"), sink.calls)
    }

    private fun TestScope.follow() =
        ConsentedDiagnostics(sink, consents, StandardTestDispatcher(testScheduler)).also { diagnostics ->
            backgroundScope.launch { diagnostics.followConsent() }
            runCurrent()
        }

    private fun started(id: String) = DiagnosticEvent.JourneyStarted(id)

    private class RecordingSink : DiagnosticsSink {
        val calls = mutableListOf<String>()

        override fun start(consent: DiagnosticsConsent.Granted) {
            calls += "start"
        }

        override fun stop() {
            calls += "stop"
        }

        override fun recordConsent(consent: DiagnosticsConsent.Granted) {
            calls += "consent"
        }

        override fun log(event: DiagnosticEvent) {
            calls += "log ${event.attributes["journey_id"]}"
        }

        override fun report(failure: Throwable) {
            calls += "report ${failure.message}"
        }
    }
}
