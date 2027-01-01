package com.helstop.feature.profile.diagnostics

import com.helstop.core.data.privacy.DiagnosticsConsent
import com.helstop.core.testing.fakes.FakeDiagnosticsConsentRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val consents = FakeDiagnosticsConsentRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun asksUntilThePlayerAnswers() = runTest(dispatcher) {
        val viewModel = open()
        assertTrue(viewModel.shown().needsAnswer)
        assertFalse("never on by default", viewModel.shown().isOn)

        viewModel.onAnswer(true)
        runCurrent()
        assertFalse(viewModel.shown().needsAnswer)
        assertTrue(viewModel.shown().isOn)

        viewModel.onAnswer(false)
        runCurrent()
        assertFalse(viewModel.shown().needsAnswer)
        assertFalse(viewModel.shown().isOn)
        assertEquals(FakeDiagnosticsConsentRepository.SAMPLE_CONSENT.installId, viewModel.shown().installId)
    }

    @Test
    fun hidesEverythingWhenTheBuildCannotSend() = runTest(dispatcher) {
        consents.consent.value = DiagnosticsConsent.Unavailable
        assertEquals(DiagnosticsUiState.Hidden, open().uiState.value)
    }

    @Test
    fun turnsOffAtOnceAndSaysWhenItCouldNotBeSaved() = runTest(dispatcher) {
        consents.consent.value = FakeDiagnosticsConsentRepository.SAMPLE_CONSENT
        consents.saveResult = Result.failure(IOException("disk"))
        val viewModel = open()

        viewModel.onAnswer(false)
        runCurrent()
        assertFalse(viewModel.shown().isOn)
        assertEquals(false, viewModel.shown().unsavedAnswer)
        assertEquals("still said after leaving Profile", false, open().shown().unsavedAnswer)

        consents.saveResult = Result.success(Unit)
        viewModel.onAnswer(false)
        runCurrent()
        assertFalse(viewModel.shown().isOn)
        assertNull(viewModel.shown().unsavedAnswer)
    }

    @Test
    fun staysOffAndSaysSoWhenTurningOnCouldNotBeSaved() = runTest(dispatcher) {
        consents.saveResult = Result.failure(IOException("disk"))
        val viewModel = open()

        viewModel.onAnswer(true)
        runCurrent()
        assertFalse(viewModel.shown().isOn)
        assertEquals(true, viewModel.shown().unsavedAnswer)
    }

    @Test
    fun theSwitchCanTurnReportsOffButNotOn() = runTest(dispatcher) {
        consents.consent.value = DiagnosticsConsent.Declined(installId = null)
        val viewModel = open()
        var timesAsked = 0
        val actions = viewModel.switchActions(onAsk = { timesAsked++ })

        actions.onAsk()
        actions.onRetryAnswer()
        actions.onTurnOff()
        runCurrent()
        assertEquals(1, timesAsked)
        assertFalse(viewModel.shown().isOn)

        viewModel.onAnswer(true)
        runCurrent()
        assertTrue(viewModel.shown().isOn)
        actions.onTurnOff()
        runCurrent()
        assertFalse(viewModel.shown().isOn)
    }

    @Test
    fun tryingAgainSavesTheAnswerThatThePlayerGave() = runTest(dispatcher) {
        consents.saveResult = Result.failure(IOException("disk"))
        val viewModel = open()
        viewModel.onAnswer(true)
        runCurrent()

        consents.saveResult = Result.success(Unit)
        viewModel.onRetryAnswer()
        runCurrent()
        assertTrue(viewModel.shown().isOn)
        assertNull(viewModel.shown().unsavedAnswer)
    }

    private fun TestScope.open() = DiagnosticsViewModel(consents).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
    }

    private fun DiagnosticsViewModel.shown() = uiState.value as DiagnosticsUiState.Shown
}
