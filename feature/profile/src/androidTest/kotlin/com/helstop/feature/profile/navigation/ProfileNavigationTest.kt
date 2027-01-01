package com.helstop.feature.profile.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.helstop.core.data.privacy.DiagnosticsConsent
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.testing.fakes.FakeDataAttributionRepository
import com.helstop.core.testing.fakes.FakeDiagnosticsConsentRepository
import com.helstop.core.testing.fakes.FakeProgressionRepository
import com.helstop.feature.profile.ProfileViewModel
import com.helstop.feature.profile.diagnostics.DiagnosticsViewModel
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val QUESTION = "Send crash and problem reports?"

/** Goes through the real navigation of Profile, with nothing but the repositories replaced. */
class ProfileNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val declined = DiagnosticsConsent.Declined(installId = null)
    private val consents = FakeDiagnosticsConsentRepository(initial = declined)

    @Test
    fun reportsCannotBeTurnedOnWithoutTheQuestion() {
        openProfile()

        switch().performScrollTo().assertIsOff().performClick()
        composeRule.onNodeWithText(QUESTION).assertIsDisplayed()
        assertEquals("a tap on the switch only asks", declined, consents.consent.value)

        composeRule.onNodeWithContentDescription("Close").assertHeightIsAtLeast(48.dp).performClick()
        switch().assertIsOff()
        assertEquals("closing leaves reports off", declined, consents.consent.value)

        switch().performClick()
        composeRule.onNodeWithText(QUESTION).assertIsDisplayed()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        switch().assertIsOff()
        assertEquals("so does Back", declined, consents.consent.value)

        switch().performClick()
        composeRule.onNodeWithText("Send reports").performClick()
        switch().assertIsOn()
        assertTrue(isGranted())
    }

    @Test
    fun reportsAreTurnedOffWithOneTap() {
        consents.consent.value = FakeDiagnosticsConsentRepository.SAMPLE_CONSENT
        openProfile()

        switch().performScrollTo().assertIsOn().performClick().assertIsOff()
        composeRule.onNodeWithText(QUESTION).assertDoesNotExist()
        assertFalse(isGranted())
    }

    @Test
    fun thePageAboutReportsAsksTheSameQuestionAndThenShowsTheId() {
        openProfile()
        composeRule.onNodeWithText("What the reports contain").performScrollTo().performClick()
        composeRule.onNodeWithText("What is never sent").assertIsDisplayed()
        composeRule.onNodeWithText("ID of your reports").assertDoesNotExist()

        switch().performClick()
        composeRule.onNodeWithText(QUESTION).assertIsDisplayed()
        assertFalse(isGranted())
        composeRule.onNodeWithText("Send reports").performClick()

        switch().assertIsOn()
        composeRule.onNodeWithText(FakeDiagnosticsConsentRepository.SAMPLE_CONSENT.installId).performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Map and data credits").assertExists()
    }

    @Test
    fun aYesThatWasNotSaved_isStillKnownInProfile() {
        consents.saveResult = Result.failure(IOException("disk"))
        openProfile()
        switch().performScrollTo().performClick()
        composeRule.onNodeWithText("Send reports").performClick()

        switch().assertIsOff()
        composeRule.onNodeWithText("Your choice wasn't saved, so reports stay off.").assertExists()

        consents.saveResult = Result.success(Unit)
        composeRule.onNodeWithText("Try again").performScrollTo().performClick()
        switch().assertIsOn()
        composeRule.onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun creditsOpenAndCloseAgain() {
        openProfile()
        composeRule.onNodeWithText("Map and data credits").performScrollTo().performClick()
        composeRule.onNodeWithText("Map drawn with MapLibre.").assertExists()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("App").assertExists()
    }

    private fun switch() = composeRule.onNode(isToggleable())

    private fun isGranted() = consents.consent.value is DiagnosticsConsent.Granted

    private fun openProfile() = composeRule.setContent {
        HelStopTheme {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = ProfileDestination) {
                profileDestinations(
                    navController = navController,
                    onGoToExplore = {},
                    profileViewModel = { owner ->
                        viewModel(owner) {
                            ProfileViewModel(FakeProgressionRepository(), FakeDataAttributionRepository())
                        }
                    },
                    diagnosticsViewModel = { owner -> viewModel(owner) { DiagnosticsViewModel(consents) } },
                )
            }
        }
    }
}
