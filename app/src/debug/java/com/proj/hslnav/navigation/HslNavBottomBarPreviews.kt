package com.proj.hslnav.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.proj.hslnav.core.designsystem.HslNavTheme

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true)
@Composable
private fun HslNavBottomBarPreview() {
    HslNavTheme {
        HslNavBottomBar(selectedTab = TopLevelDestination.Explore, onSelectTab = {})
    }
}
