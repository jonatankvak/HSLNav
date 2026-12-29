package com.proj.hslnav.feature.profile.diagnostics

import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.data.privacy.DiagnosticsConsent
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.testing.fakes.FakeDiagnosticsConsentRepository
import java.io.IOException
import org.junit.Assert.assertEquals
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
    fun profileTurnsItOffWithOneTap() {
        openProfile()
        composeRule.onNode(isToggleable() and hasText("Send reports")).assertIsOn().performClick().assertIsOff()
        composeRule.onNodeWithText(FakeDiagnosticsConsentRepository.SAMPLE_CONSENT.installId, substring = true)
            .assertExists()
    }

    @Test
    fun aNoThatCouldNotBeSavedCanBeTriedAgain() {
        consents.saveResult = Result.failure(IOException("disk"))
        openProfile()
        composeRule.onNode(isToggleable()).performClick().assertIsOff()
        composeRule.onNodeWithText("could not be saved", substring = true).assertIsDisplayed()

        consents.saveResult = Result.success(Unit)
        composeRule.onNodeWithText("Try again").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("could not be saved", substring = true).assertDoesNotExist()
        composeRule.onNode(isToggleable()).assertIsOff()
    }

    private fun openProfile() {
        consents.consent.value = FakeDiagnosticsConsentRepository.SAMPLE_CONSENT
        val viewModel = DiagnosticsViewModel(consents)
        composeRule.setContent {
            HslNavTheme {
                val state by viewModel.uiState.collectAsState()
                (state as? DiagnosticsUiState.Shown)?.let { DiagnosticsSection(it, viewModel::onAnswer) }
            }
        }
    }

    private fun openApp() {
        val viewModel = DiagnosticsViewModel(consents)
        composeRule.setContent {
            HslNavTheme { DiagnosticsQuestionGate(viewModel) { Text("The app") } }
        }
    }
}
