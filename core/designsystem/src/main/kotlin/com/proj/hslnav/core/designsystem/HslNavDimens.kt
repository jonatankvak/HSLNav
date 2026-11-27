package com.proj.hslnav.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Spatial, border, and radius constants aligned to the `4.dp` / `8.dp` grid and concentric radius
 * rule (`outerRadius = innerRadius + padding`) in `hslnav-mobile-craft`.
 */
object HslNavDimens {
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space32 = 32.dp

    val Hairline = 1.dp
    val CheckboxBorder = 1.8.dp
    val MinTouchTarget = 48.dp

    /** Whisper-soft elevation reserved strictly for chrome floating over the map basemap. */
    val MapFloatElevation = 4.dp
    const val MapFloatShadowAlpha = 0.08f

    val ProgressTrackHeight = 4.dp
    val LiveDotSize = 8.dp
    val CheckboxVisualSize = 22.dp
    val BottomBarContentHeight = 68.dp
    val BottomBarIconSize = 22.dp

    val RadiusCheckbox = 6.dp
    val RadiusCardInner = 12.dp
    val RadiusCard = 20.dp
    val RadiusPill = 22.dp
    val RadiusSheet = 26.dp
    val RadiusButton = 26.dp
}

val HslNavShapes = Shapes(
    extraSmall = RoundedCornerShape(HslNavDimens.RadiusCheckbox),
    small = RoundedCornerShape(HslNavDimens.RadiusCardInner),
    medium = RoundedCornerShape(HslNavDimens.RadiusCard),
    large = RoundedCornerShape(HslNavDimens.RadiusSheet),
    extraLarge = RoundedCornerShape(HslNavDimens.RadiusSheet),
)
