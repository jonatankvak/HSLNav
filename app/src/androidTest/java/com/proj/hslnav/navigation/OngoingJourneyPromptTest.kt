package com.proj.hslnav.navigation

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.designsystem.HslNavTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OngoingJourneyPromptTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun beforeRevealQuestionStacksBelowCopyOnNarrowScreenAtLargestFontScale() {
        assertStackedAtLargestFontScale(
            prompt = OngoingJourneyPrompt.Question("Which vehicle were you on?", isBeforeReveal = true),
            title = "Which vehicle were you on?",
            action = "Answer",
        )
    }

    @Test
    fun nothingVerifiedStacksBelowCopyOnNarrowScreenAtLargestFontScale() {
        assertStackedAtLargestFontScale(
            prompt = OngoingJourneyPrompt.NothingVerified,
            title = "No rides verified",
            action = "See why",
        )
    }

    private fun assertStackedAtLargestFontScale(
        prompt: OngoingJourneyPrompt,
        title: String,
        action: String,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                HslNavTheme {
                    OngoingJourneyPromptBar(
                        prompt = prompt,
                        onOpen = {},
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }

        val copyNode = composeRule.onNodeWithText(title, substring = true).assertIsDisplayed()
        val actionNode = composeRule.onNodeWithText(action).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        val layouts = mutableListOf<TextLayoutResult>()
        actionNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("$action is cut off", layouts.single().isLineEllipsized(0))
        assertTrue(
            "action should stack below copy at 2x font scale",
            actionNode.getUnclippedBoundsInRoot().top >= copyNode.getUnclippedBoundsInRoot().bottom,
        )
    }
}
