package com.helstop.core.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HelStopSettingRowsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun switchRow_onlyMovesWhenItsOwnerAgrees() {
        var isOn by mutableStateOf(false)
        val asked = mutableListOf<Boolean>()
        composeRule.setContent {
            HelStopTheme { HelStopSwitchRow(title = "Reports", checked = isOn, onCheckedChange = { asked += it }) }
        }
        val row = composeRule.onNode(isToggleable() and hasText("Reports"))

        row.assertHeightIsAtLeast(48.dp).assertIsOff().performClick().assertIsOff()
        assertEquals(listOf(true), asked)

        isOn = true
        row.assertIsOn()
    }

    @Test
    fun disabledSettingRow_ignoresTaps() {
        var clicks = 0
        var isEnabled by mutableStateOf(true)
        composeRule.setContent {
            HelStopTheme { HelStopSettingRow(title = "Reset", onClick = { clicks++ }, enabled = isEnabled) }
        }
        composeRule.onNodeWithText("Reset").assertHeightIsAtLeast(48.dp).performClick()

        isEnabled = false
        composeRule.onNodeWithText("Reset").assertIsNotEnabled().performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }
}
