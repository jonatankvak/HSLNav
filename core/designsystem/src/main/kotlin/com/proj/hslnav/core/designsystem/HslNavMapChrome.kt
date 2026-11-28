package com.proj.hslnav.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Compact pill for controls that float on top of the map, such as the territory badge, the mode
 * filter button, or the "Exploring remotely" notice.
 *
 * It is the only primitive (besides map-floating cards and buttons) allowed to cast a shadow, so it
 * stays readable over streets and water. Do not use it on plain screen backgrounds.
 *
 * @param selected highlights the pill with the soft accent fill, e.g. when a mode filter is active.
 * @param onClick makes the pill tappable; the touch target grows to 48 dp while the pill keeps its
 * compact visual size. Leave `null` for purely informational pills.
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

    val clickModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier)
            .shadow(
                elevation = HslNavDimens.MapFloatElevation,
                shape = shape,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            )
            .then(clickModifier),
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

/**
 * "Live · 06:42" indicator shown while a journey is being recorded. The red dot pulses gently
 * unless the user has turned off system animations.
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
