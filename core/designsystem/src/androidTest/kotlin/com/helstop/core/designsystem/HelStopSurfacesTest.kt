package com.helstop.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelStopSurfacesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun floatingCard_reservesRoomForItsShadow() {
        composeRule.setContent {
            HelStopTheme {
                Column {
                    listOf(false, true).forEach { floating ->
                        Column(Modifier.testTag("floating=$floating")) {
                            HelStopSurfaceCard(floatingOverMap = floating, contentPadding = PaddingValues(0.dp)) {
                                Spacer(Modifier.size(100.dp))
                            }
                        }
                    }
                }
            }
        }

        assertEquals(100f, heightOf("floating=false"), 0.5f)
        assertEquals(103f, heightOf("floating=true"), 0.5f)
    }

    @Test
    fun challengeCard_showsItsMissionAndReward() {
        composeRule.setContent {
            HelStopTheme {
                HelStopChallengeCard(
                    eyebrow = "Suggested challenge",
                    title = "Discover 1 Tram stop nearby",
                    subtitle = "0 / 1 · Ride past Kallion virastotalo",
                    xpRewardLabel = "+50 XP",
                    modifier = Modifier.width(320.dp),
                )
            }
        }

        composeRule.onNodeWithText("Suggested challenge").assertIsDisplayed()
        composeRule.onNodeWithText("Discover 1 Tram stop nearby").assertIsDisplayed()
        composeRule.onNodeWithText("0 / 1 · Ride past Kallion virastotalo").assertIsDisplayed()
        composeRule.onNodeWithText("+50 XP").assertIsDisplayed()
    }

    @Test
    fun selectableListRow_reportsSelectionAndTaps() {
        var clicks = 0
        composeRule.setContent {
            HelStopTheme {
                HelStopListRow(title = "Hakaniemi", selected = true, onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithText("Hakaniemi")
            .assertIsSelected()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun plainListRow_isNotClickable() {
        composeRule.setContent {
            HelStopTheme {
                HelStopListRow(title = "Hakaniemi", subtitle = "Metro · 120 m away")
            }
        }

        composeRule.onNodeWithText("Metro · 120 m away").assertIsDisplayed()
        composeRule.onNodeWithText("Hakaniemi").assertHasNoClickAction()
    }

    private fun heightOf(tag: String) = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().height.value
}
