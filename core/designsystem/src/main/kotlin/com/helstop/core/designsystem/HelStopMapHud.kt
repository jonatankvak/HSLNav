package com.helstop.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Floating map HUD pill (`DESIGN.md` §3): crisp white `surface`, `1.5.dp` asphalt ink border,
 * and `3.dp` solid bottom offset shadow so controls stay legible over sunlit Helsinki streets
 * and archipelago water.
 */
@Composable
fun HelStopMapOverlayPill(
    modifier: Modifier = Modifier,
    floatingOverMap: Boolean = true,
    containerColor: Color = HelStopTheme.colors.surface,
    contentColor: Color = HelStopTheme.colors.inkPrimary,
    borderColor: Color = HelStopTheme.colors.borderStrong,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(HelStopDimens.RadiusPill)

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .defaultMinSize(
                    minWidth = HelStopDimens.MinTouchTarget,
                    minHeight = HelStopDimens.MinTouchTarget,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            MapOverlayPillSurface(
                shape = shape,
                floatingOverMap = floatingOverMap,
                containerColor = containerColor,
                contentColor = contentColor,
                borderColor = borderColor,
                contentPadding = contentPadding,
                interactionSource = interactionSource,
                content = content,
            )
        }
    } else {
        MapOverlayPillSurface(
            modifier = modifier,
            shape = shape,
            floatingOverMap = floatingOverMap,
            containerColor = containerColor,
            contentColor = contentColor,
            borderColor = borderColor,
            contentPadding = contentPadding,
            content = content,
        )
    }
}

@Composable
private fun MapOverlayPillSurface(
    shape: Shape,
    floatingOverMap: Boolean,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = HelStopTheme.colors
    val indicationModifier = if (interactionSource != null) {
        Modifier.indication(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
        )
    } else {
        Modifier
    }
    val shadowModifier = if (floatingOverMap) {
        Modifier
            .padding(bottom = HelStopDimens.TactileLip)
            .tactileOffsetShadow(
                offsetY = HelStopDimens.TactileLip,
                cornerRadius = HelStopDimens.RadiusPill,
                color = colors.borderStrong,
            )
    } else {
        Modifier
    }
    Surface(
        modifier = modifier.then(shadowModifier),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(HelStopDimens.BorderStrong, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .then(indicationModifier)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            content = content,
        )
    }
}

/** `48.dp × 48.dp` tactile square-rounded button that floats over a map. */
@Composable
fun HelStopMapIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val shape = RoundedCornerShape(HelStopDimens.RadiusButton)

    Surface(
        onClick = onClick,
        modifier = modifier
            .padding(bottom = HelStopDimens.TactileLip)
            .size(HelStopDimens.MinTouchTarget)
            .tactileOffsetShadow(
                offsetY = HelStopDimens.TactileLip,
                cornerRadius = HelStopDimens.RadiusButton,
                color = colors.borderStrong,
            ),
        shape = shape,
        color = colors.surface,
        contentColor = colors.inkPrimary,
        border = BorderStroke(HelStopDimens.BorderStrong, colors.borderStrong),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
                tint = colors.inkPrimary,
            )
        }
    }
}
