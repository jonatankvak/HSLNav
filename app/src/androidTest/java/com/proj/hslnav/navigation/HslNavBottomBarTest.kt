package com.proj.hslnav.navigation

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HslNavBottomBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun labelsAreComplete_onANarrowScreenWithTheDefaultTextSize() = assertLabelsAreComplete(fontScale = 1f)

    @Test
    fun labelsAreComplete_onANarrowScreenBeforeTheyMoveBelowTheIcon() = assertLabelsAreComplete(fontScale = 1.15f)

    @Test
    fun labelsAreComplete_onANarrowScreenWithTheLargestTextSize() = assertLabelsAreComplete(fontScale = 2f)

    private fun assertLabelsAreComplete(fontScale: Float) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                HslNavTheme {
                    // 320 dp is the narrowest that Android's display size setting makes a phone. The
                    // longest label is selected, because then it is also bold.
                    HslNavBottomBar(
                        selectedTab = HslNavBottomTab.Journeys,
                        onSelectTab = {},
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }

        HslNavBottomTab.entries.forEach { tab ->
            val layouts = mutableListOf<TextLayoutResult>()
            composeRule.onNodeWithText(tab.label)
                .assertHeightIsAtLeast(48.dp)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse("${tab.label} is cut off", layouts.single().isLineEllipsized(0))
        }
    }
}
