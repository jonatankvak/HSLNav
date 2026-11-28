package com.proj.hslnav.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Flat white card with a 1 dp hairline border. Use [floatingOverMap] only when the card sits on
 * top of the map (adds a soft shadow); on regular screens cards stay flat. Never nest cards.
 */
@Composable
fun HslNavSurfaceCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(HslNavDimens.RadiusCard),
    containerColor: Color = HslNavTheme.colors.surface,
    borderColor: Color = HslNavTheme.colors.hairline,
    floatingOverMap: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = HslNavDimens.Space16,
        vertical = HslNavDimens.Space16,
    ),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HslNavTheme.colors

    val shadowModifier = if (floatingOverMap) {
        val shadowTint = colors.inkPrimary.copy(alpha = HslNavDimens.MapFloatShadowAlpha)
        Modifier.shadow(
            elevation = HslNavDimens.MapFloatElevation,
            shape = shape,
            ambientColor = shadowTint,
            spotColor = shadowTint,
        )
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null) {
        Modifier
            .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .then(shadowModifier)
            .then(clickModifier),
        shape = shape,
        color = containerColor,
        contentColor = colors.inkPrimary,
        border = BorderStroke(HslNavDimens.Hairline, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun HslNavHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
    endIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent, end = endIndent),
        thickness = HslNavDimens.Hairline,
        color = HslNavTheme.colors.hairline,
    )
}

/**
 * Full-width list row used instead of nested cards (nearby stops, review stops, journey history).
 * Titles and subtitles are single-line and ellipsized, since Helsinki stop names can be long.
 */
@Composable
fun HslNavListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    muted: Boolean = false,
    showTopDivider: Boolean = false,
    showBottomDivider: Boolean = false,
    dividerStartIndent: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 14.dp),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HslNavHairlineDivider(startIndent = dividerStartIndent)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(clickModifier)
                .defaultMinSize(minHeight = HslNavDimens.MinTouchTarget)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    leading()
                    Spacer(modifier = Modifier.width(HslNavDimens.Space12))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (muted) colors.inkMuted else colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Normal,
                            ),
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(HslNavDimens.Space12))
                trailing()
            }
        }
        if (showBottomDivider) {
            HslNavHairlineDivider(startIndent = dividerStartIndent)
        }
    }
}
