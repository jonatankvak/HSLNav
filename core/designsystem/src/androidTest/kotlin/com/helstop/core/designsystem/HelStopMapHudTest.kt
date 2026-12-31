package com.helstop.core.designsystem

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelStopMapHudTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun clickableOverlayPill_growsToTheTouchTargetAndReportsTaps() {
        var clicks = 0
        composeRule.setContent {
            HelStopTheme {
                HelStopMapOverlayPill(modifier = Modifier.testTag(TAG), onClick = { clicks++ }) { Text("8") }
            }
        }

        composeRule.onNodeWithTag(TAG)
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun overlayPillWithoutAction_isNotClickable() {
        composeRule.setContent {
            HelStopTheme {
                HelStopMapOverlayPill(modifier = Modifier.testTag(TAG)) { Text("Kallio") }
            }
        }

        composeRule.onNodeWithTag(TAG).assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun mapIconButton_isALabelledTouchTarget() {
        var clicks = 0
        composeRule.setContent {
            HelStopTheme {
                HelStopMapIconButton(
                    icon = HelStopIcons.Recenter,
                    contentDescription = "Recenter map",
                    onClick = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("Recenter map")
            .assertHeightIsEqualTo(48.dp)
            .assertWidthIsEqualTo(48.dp)
            .performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    private companion object {
        const val TAG = "pill"
    }
}
