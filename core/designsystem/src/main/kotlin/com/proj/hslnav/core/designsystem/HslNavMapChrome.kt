package com.proj.hslnav.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Floating map overlay pill (`surface` `#FFFFFF`, `1.dp` `hairline` border, whisper-soft
 * `#141A21` 8% map-float shadow). Reserved strictly for chrome floating over the OpenFreeMap
 * basemap (territory badge, mode filter trigger, remote-mode status pill).
 *
 * When [onClick] is non-null, guarantees an accessible `48.dp` minimum touch height while keeping
 * the visible pill compact (`36–38.dp`).
 */
@Composable
fun HslNavMapOverlayPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = HslNavTheme.colors
    val shape = RoundedCornerShape(HslNavDimens.RadiusPill)
    val containerColor = if (selected) colors.accentSoft else colors.surface
    val contentColor = if (selected) colors.accentOnSoft else colors.inkPrimary
    val borderColor = if (selected) colors.accentSoft else colors.hairline
    val shadowTint = colors.inkPrimary.copy(alpha = HslNavDimens.MapFloatShadowAlpha)

    val pillModifier = Modifier.shadow(
        elevation = HslNavDimens.MapFloatElevation,
        shape = shape,
        ambientColor = shadowTint,
        spotColor = shadowTint,
    )

    if (onClick != null) {
        Box(
            modifier = modifier.defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                onClick = onClick,
                modifier = pillModifier,
                shape = shape,
                color = containerColor,
                contentColor = contentColor,
                border = BorderStroke(HslNavDimens.Hairline, borderColor),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(contentPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                    content = content,
                )
            }
        }
    } else {
        Surface(
            modifier = modifier.then(pillModifier),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(HslNavDimens.Hairline, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
                content = content,
            )
        }
    }
}

/**
 * Quiet floating recording status pill matching Figma `02B Journey in Progress` (`node-id=52:285`):
 * neutral `surface` pill with `1.dp` `hairline` border, `8.dp` `#B54434` (`live`) dot with a
 * gentle low-amplitude pulse, and tabular-numeral elapsed duration (`"Live  ·  06:42"`).
 *
 * Respects reduced motion (`ANIMATOR_DURATION_SCALE == 0f`) by keeping the dot steady without pulse.
 */
@Composable
fun HslNavLiveRecordingPill(
    elapsedText: String,
    modifier: Modifier = Modifier,
    label: String = "Live",
    pulsing: Boolean = true,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val dotAlpha = if (pulsing && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "HslNavLiveDotPulse")
        val animatedAlpha by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = HslNavMotion.LivePulseDurationMs,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "HslNavLiveDotAlpha",
        )
        animatedAlpha
    } else {
        1f
    }

    HslNavMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "$label, $elapsedText"
        },
        contentPadding = PaddingValues(start = 14.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(HslNavDimens.LiveDotSize)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(colors.live),
        )
        HslNavTabularText(
            text = "$label  ·  $elapsedText",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.inkPrimary,
            maxLines = 1,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF2F3F0)
@Composable
private fun HslNavMapChromePreview() {
    HslNavTheme {
        Column(
            modifier = Modifier.padding(HslNavDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
        ) {
            HslNavMapOverlayPill {
                Box(
                    modifier = Modifier
                        .size(HslNavDimens.LiveDotSize)
                        .clip(CircleShape)
                        .background(HslNavTheme.colors.accent),
                )
                Text(
                    text = "Central Helsinki",
                    style = MaterialTheme.typography.titleSmall,
                    color = HslNavTheme.colors.inkPrimary,
                )
                HslNavTabularText(
                    text = "9 / 16",
                    style = MaterialTheme.typography.labelMedium,
                    color = HslNavTheme.colors.inkMuted,
                )
            }
            HslNavLiveRecordingPill(elapsedText = "06:42")
        }
    }
}
