package com.helstop.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.designsystem.HelStopTheme

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true)
@Composable
private fun HelStopBottomBarPreview() {
    HelStopTheme {
        HelStopBottomBar(selectedTab = TopLevelDestination.Explore, onSelectTab = {})
    }
}
