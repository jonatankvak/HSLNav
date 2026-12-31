package com.helstop.app.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.designsystem.HelStopTheme

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun OngoingJourneyQuestionPromptPreview() {
    PromptAboveBottomBar(
        prompt = OngoingJourneyPrompt.Question("Which vehicle were you on?", isBeforeReveal = true),
        selectedTab = TopLevelDestination.Journeys,
    )
}

@Preview(showBackground = true, widthDp = 360)
@Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun OngoingJourneyNothingVerifiedPromptPreview() {
    PromptAboveBottomBar(
        prompt = OngoingJourneyPrompt.NothingVerified,
        selectedTab = TopLevelDestination.Profile,
    )
}

@Composable
private fun PromptAboveBottomBar(prompt: OngoingJourneyPrompt, selectedTab: TopLevelDestination) {
    HelStopTheme {
        Column {
            OngoingJourneyPromptBar(prompt = prompt, onOpen = {})
            HelStopBottomBar(selectedTab = selectedTab, onSelectTab = {})
        }
    }
}
