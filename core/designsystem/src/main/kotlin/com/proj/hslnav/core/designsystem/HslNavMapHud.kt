package com.proj.hslnav.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Floating map HUD pill (`DESIGN.md` §3): crisp white `surface`, `1.5.dp` asphalt ink border,
 * and `3.dp` solid bottom offset shadow so controls stay legible over sunlit Helsinki streets
 * and archipelago water.
 */
@Composable
fun HslNavMapOverlayPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    floatingOverMap: Boolean = true,
    containerColor: Color = if (selected) HslNavTheme.colors.actionSoft else HslNavTheme.colors.surface,
    contentColor: Color = if (selected) HslNavTheme.colors.actionOnSoft else HslNavTheme.colors.inkPrimary,
    borderColor: Color = HslNavTheme.colors.borderStrong,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(HslNavDimens.RadiusPill)

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = modifier
                .defaultMinSize(
                    minWidth = HslNavDimens.MinTouchTarget,
                    minHeight = HslNavDimens.MinTouchTarget,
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
    val colors = HslNavTheme.colors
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
            .padding(bottom = HslNavDimens.TactileLip)
            .tactileOffsetShadow(
                offsetY = HslNavDimens.TactileLip,
                cornerRadius = HslNavDimens.RadiusPill,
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
        border = BorderStroke(HslNavDimens.BorderStrong, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .then(indicationModifier)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
            content = content,
        )
    }
}

/**
 * Top-left Explore **Level & XP HUD Pill** (`DESIGN.md` §7.1): Gold level circle with ink border,
 * tabular `LV X · Y XP` readout, and mini tactile Gold progress bar.
 */
@Composable
fun HslNavLevelHudPill(
    level: Int,
    totalXp: Int,
    levelProgressFraction: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    HslNavMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Level $level, $totalXp XP"
        },
        contentPadding = PaddingValues(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(colors.reward)
                .border(HslNavDimens.BorderStrong, colors.borderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            HslNavTabularText(
                text = "$level",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onReward,
                maxLines = 1,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HslNavTabularText(
                text = "LV $level · $totalXp XP",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                ),
                color = colors.inkPrimary,
                maxLines = 1,
            )
            HslNavProgressBar(
                progress = levelProgressFraction,
                height = HslNavDimens.MiniProgressTrackHeight,
                fillColor = colors.reward,
                modifier = Modifier.width(88.dp),
            )
        }
    }
}

/**
 * Compact `48.dp × 48.dp` tactile square-rounded map recenter button (`DESIGN.md` §7.1).
 */
@Composable
fun HslNavRecenterFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Recenter map",
) {
    HslNavMapIconButton(
        icon = HslNavIcons.Recenter,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
    )
}

/** `48.dp × 48.dp` tactile square-rounded button that floats over a map. */
@Composable
fun HslNavMapIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val shape = RoundedCornerShape(HslNavDimens.RadiusButton)

    Surface(
        onClick = onClick,
        modifier = modifier
            .padding(bottom = HslNavDimens.TactileLip)
            .size(HslNavDimens.MinTouchTarget)
            .tactileOffsetShadow(
                offsetY = HslNavDimens.TactileLip,
                cornerRadius = HslNavDimens.RadiusButton,
                color = colors.borderStrong,
            ),
        shape = shape,
        color = colors.surface,
        contentColor = colors.inkPrimary,
        border = BorderStroke(HslNavDimens.BorderStrong, colors.borderStrong),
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

/**
 * Pulsing Live Coral status indicator (`DESIGN.md` §2.4 & §7.2). Respects Reduced Motion and
 * defers infinite animation reads to `graphicsLayer` so the pill avoids per-frame recomposition.
 */
@Composable
fun HslNavLivePill(
    modifier: Modifier = Modifier,
    elapsedText: String? = null,
    label: String = "LIVE",
    pulsing: Boolean = true,
    floatingOverMap: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val dotAlphaState: State<Float> = if (pulsing && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "HslNavLiveDotPulse")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = HslNavMotion.LivePulseDurationMs,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "HslNavLiveDotAlpha",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val text = if (elapsedText.isNullOrBlank()) label else "$label · $elapsedText"
    val description = if (elapsedText.isNullOrBlank()) label else "$label, $elapsedText"

    HslNavMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = description
        },
        floatingOverMap = floatingOverMap,
        containerColor = colors.liveSoft,
        contentColor = colors.liveOnSoft,
        borderColor = colors.live,
        contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Box(
            modifier = Modifier.size(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { alpha = dotAlphaState.value * 0.3f }
                    .clip(CircleShape)
                    .background(colors.live),
            )
            Box(
                modifier = Modifier
                    .size(HslNavDimens.LiveDotSize)
                    .graphicsLayer { alpha = dotAlphaState.value }
                    .clip(CircleShape)
                    .background(colors.live),
            )
        }
        HslNavTabularText(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.liveOnSoft,
            maxLines = 1,
        )
    }
}
