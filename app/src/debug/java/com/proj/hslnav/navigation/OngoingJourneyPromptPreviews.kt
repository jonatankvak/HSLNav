package com.proj.hslnav.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.core.designsystem.HslNavTheme

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun OngoingJourneyQuestionPromptPreview() {
    PromptAboveBottomBar(
        prompt = OngoingJourneyPrompt.Question("Which vehicle were you on?", isBeforeReveal = true),
        selectedTab = HslNavBottomTab.Journeys,
    )
}

@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun OngoingJourneyNothingVerifiedPromptPreview() {
    PromptAboveBottomBar(
        prompt = OngoingJourneyPrompt.NothingVerified,
        selectedTab = HslNavBottomTab.Profile,
    )
}

@Composable
private fun PromptAboveBottomBar(prompt: OngoingJourneyPrompt, selectedTab: HslNavBottomTab) {
    HslNavTheme {
        Column {
            OngoingJourneyPromptBar(prompt = prompt, onOpen = {})
            HslNavBottomBar(selectedTab = selectedTab, onSelectTab = {})
        }
    }
}
