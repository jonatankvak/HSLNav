package com.helstop.feature.profile.diagnostics

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.helstop.core.data.privacy.DiagnosticsConsent
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.testing.fakes.FakeDiagnosticsConsentRepository
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val QUESTION = "Send crash and problem reports?"

class DiagnosticsQuestionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val consents = FakeDiagnosticsConsentRepository()

    @Test
    fun theAppOpensAfterEitherAnswer_andBothAreEquallyEasy() {
        openApp()
        composeRule.onNodeWithText("The app").assertDoesNotExist()
        composeRule.onNodeWithText(QUESTION).assertIsDisplayed()

        val no = composeRule.onNodeWithText("Don't send").assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        val yes = composeRule.onNodeWithText("Send reports").getUnclippedBoundsInRoot()
        assertEquals((no.right - no.left).value, (yes.right - yes.left).value, 1f)
        assertEquals(no.top.value, yes.top.value, 1f)

        composeRule.onNodeWithText("Don't send").performClick()
        composeRule.onNodeWithText("The app").assertIsDisplayed()
        assertEquals(false, consents.consent.value is DiagnosticsConsent.Granted)
    }

    @Test
    fun theFullNoticeCanBeReadBeforeAnswering() {
        openApp()
        composeRule.onNodeWithText("Read the privacy notice").performScrollTo().performClick()
        composeRule.onNodeWithText("Your rights").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText(QUESTION).assertIsDisplayed()
    }

    @Test
    fun aFailedSaveDoesNotLockThePlayerOut() {
        consents.saveResult = Result.failure(IOException("disk"))
        openApp()
        composeRule.onNodeWithText("Send reports").performClick()
        composeRule.onNodeWithText("The app").assertIsDisplayed()
    }

    @Test
    fun nobodyIsAskedTwice() {
        consents.consent.value = DiagnosticsConsent.Declined(installId = null)
        openApp()
        composeRule.onNodeWithText("The app").assertIsDisplayed()
    }

    @Test
    fun withLargeText_theAnswersStandBelowEachOtherAndStayEqual() {
        openApp(fontScale = 2f)
        val no = composeRule.onNodeWithText("Don't send").assertIsDisplayed().getUnclippedBoundsInRoot()
        val yes = composeRule.onNodeWithText("Send reports").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(no.bottom <= yes.top)
        assertEquals((no.right - no.left).value, (yes.right - yes.left).value, 1f)
        assertEquals((no.bottom - no.top).value, (yes.bottom - yes.top).value, 1f)

        composeRule.onNodeWithText("Your choice").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Read the privacy notice").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aNoThatCouldNotBeSavedCanBeTriedAgain() {
        consents.saveResult = Result.failure(IOException("disk"))
        openSwitch()
        composeRule.onNode(isToggleable()).performClick().assertIsOff()
        composeRule.onNodeWithText("this wasn't saved", substring = true).assertIsDisplayed()

        consents.saveResult = Result.success(Unit)
        composeRule.onNodeWithText("Try again").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("this wasn't saved", substring = true).assertDoesNotExist()
        composeRule.onNode(isToggleable()).assertIsOff()
    }

    private fun openSwitch() {
        consents.consent.value = FakeDiagnosticsConsentRepository.SAMPLE_CONSENT
        val viewModel = DiagnosticsViewModel(consents)
        composeRule.setContent {
            HelStopTheme {
                val state by viewModel.uiState.collectAsState()
                (state as? DiagnosticsUiState.Shown)?.let { DiagnosticsSwitch(it, viewModel.switchActions(onAsk = {})) }
            }
        }
    }

    private fun openApp(fontScale: Float = 1f) {
        val viewModel = DiagnosticsViewModel(consents)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                HelStopTheme { DiagnosticsQuestionGate(viewModel) { Text("The app") } }
            }
        }
    }
}
