package com.helstop.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Spatial, stroke, tactile lip, and corner-radius tokens for **Helsinki Street Tactile**
 * (`DESIGN.md` §3).
 */
object HelStopDimens {
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space32 = 32.dp

    val Hairline = 1.dp
    val BorderStrong = 1.5.dp
    val TactileLip = 3.dp
    val TactileChipLip = 2.dp
    val ChallengeStripeWidth = 8.dp
    val MinTouchTarget = 48.dp

    val ProgressTrackHeight = 8.dp
    val MiniProgressTrackHeight = 6.dp
    val ProgressRingStroke = 6.dp
    val LiveDotSize = 8.dp

    /** The badge or progress ring that leads a row of a panel. */
    val PanelBadgeSize = 48.dp
    val BottomBarContentHeight = 68.dp
    val BottomBarIconSize = 20.dp

    val RadiusSmall = 6.dp
    val RadiusCardInner = 12.dp
    val RadiusButton = 14.dp
    val RadiusCard = 18.dp
    val RadiusSheet = 24.dp
    val RadiusPill = 999.dp
}

val HelStopShapes = Shapes(
    extraSmall = RoundedCornerShape(HelStopDimens.RadiusSmall),
    small = RoundedCornerShape(HelStopDimens.RadiusCardInner),
    medium = RoundedCornerShape(HelStopDimens.RadiusCard),
    large = RoundedCornerShape(HelStopDimens.RadiusSheet),
    extraLarge = RoundedCornerShape(HelStopDimens.RadiusSheet),
)
