package com.helstop.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelStopControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun primaryButton_heldPressAndReleaseSettlesWithoutInvalidPadding() {
        var clicked = false
        composeRule.setContent {
            HelStopTheme {
                HelStopPrimaryButton(text = "Start journey", onClick = { clicked = true })
            }
        }
        val button = composeRule.onNodeWithText("Start journey")
        composeRule.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(500)
        button.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.mainClock.autoAdvance = true
        button.assertHeightIsAtLeast(48.dp)
        assertTrue(clicked)
    }

    @Test
    fun disabledPrimaryButton_ignoresTaps() {
        var clicked = false
        composeRule.setContent {
            HelStopTheme {
                HelStopPrimaryButton(text = "Start journey", onClick = { clicked = true }, enabled = false)
            }
        }

        composeRule.onNodeWithText("Start journey")
            .assertIsNotEnabled()
            .performTouchInput {
                down(center)
                up()
            }

        composeRule.runOnIdle { assertFalse(clicked) }
    }

    @Test
    fun secondaryButton_isAccessibleAndReportsTaps() {
        var clicks = 0
        composeRule.setContent {
            HelStopTheme {
                HelStopSecondaryButton(text = "Retry", onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun filterChip_isAccessibleAndReportsSelection() {
        var selected by mutableStateOf(false)
        composeRule.setContent {
            HelStopTheme {
                HelStopFilterChip(
                    label = "Tram",
                    selected = selected,
                    onClick = { selected = !selected },
                    mode = TransitMode.TRAM,
                )
            }
        }
        val chip = composeRule.onNodeWithText("Tram")

        chip.assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()

        chip.assertIsSelected().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun progressBar_clampsProgressOutsideItsRange() {
        var progress by mutableStateOf(1.4f)
        composeRule.setContent {
            HelStopTheme {
                HelStopProgressBar(progress = progress)
            }
        }
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f))).assertIsDisplayed()

        progress = -0.2f

        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0f, 0f..1f))).assertIsDisplayed()
    }

    @Test
    fun progressBarWithAMark_canBeDrawnWithoutAnyRoom() {
        composeRule.setContent {
            HelStopTheme {
                Box(modifier = Modifier.size(48.dp).testTag("parent")) {
                    HelStopProgressBar(progress = 0.5f, mark = 0.4f, modifier = Modifier.requiredWidth(0.dp))
                }
            }
        }

        composeRule.onNodeWithTag("parent").captureToImage()
    }
}
