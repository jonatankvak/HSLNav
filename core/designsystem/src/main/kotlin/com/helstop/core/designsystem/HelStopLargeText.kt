package com.helstop.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/**
 * Whether the player's text is so large that badges go and things stand below each other instead of
 * side by side (`DESIGN.md` §7.1, §7.4, and §7.5).
 */
@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale > MaxRegularFontScale

private const val MaxRegularFontScale = 1.3f
