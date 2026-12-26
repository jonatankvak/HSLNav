package com.proj.hslnav.core.designsystem

import androidx.compose.ui.graphics.vector.ImageVector

enum class HslNavBottomTab(
    val label: String,
    val icon: ImageVector,
) {
    Explore(label = "Explore", icon = HslNavIcons.Explore),
    Journeys(label = "Journeys", icon = HslNavIcons.Journeys),
    Profile(label = "Profile", icon = HslNavIcons.Profile),
}
