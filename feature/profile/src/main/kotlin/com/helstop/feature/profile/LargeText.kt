package com.helstop.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/**
 * Whether the player's text is so large that things stand below each other instead of side by side
 * (`DESIGN.md` §7.4).
 */
@Composable
internal fun isLargeText(): Boolean = LocalDensity.current.fontScale > MAX_REGULAR_FONT_SCALE

private const val MAX_REGULAR_FONT_SCALE = 1.3f
