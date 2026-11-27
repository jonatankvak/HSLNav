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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Flat `1.dp` hairline surface card aligned to `DESIGN.md` rule 4.
 *
 * Uses subtle luminance lift (`surface` `#FFFFFF` over `canvas` `#F4F6F8`) plus a crisp `1.dp`
 * `hairline` border with **zero** drop shadow for static screens. Set [floatingOverMap] to `true`
 * strictly when the card floats directly over the OpenFreeMap basemap (whisper-soft ambient lift).
 * Never nest bordered cards inside another [HslNavSurfaceCard].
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

    val surfaceModifier = modifier.then(shadowModifier)
    val border = BorderStroke(HslNavDimens.Hairline, borderColor)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = surfaceModifier.defaultMinSize(minHeight = HslNavDimens.MinTouchTarget),
            shape = shape,
            color = containerColor,
            contentColor = colors.inkPrimary,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = surfaceModifier,
            shape = shape,
            color = containerColor,
            contentColor = colors.inkPrimary,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

/**
 * Structural `1.dp` hairline divider (`#DCE2E8`) used between full-width list rows and bar edges.
 */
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
 * Full-width flat hairline list row for collections (Nearby stops, Review stops, Simulated rides,
 * Territories, Journey history). Enforces a `48.dp` minimum touch height and single-line ellipsized
 * Finnish/Swedish place names.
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
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HslNavHairlineDivider(startIndent = dividerStartIndent)
        }
        Row(
            modifier = rowModifier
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
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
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

@Preview(showBackground = true, backgroundColor = 0xFFF4F6F8)
@Composable
private fun HslNavSurfaceCardAndRowsPreview() {
    HslNavTheme {
        HslNavSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HslNavDimens.Space16),
            contentPadding = PaddingValues(horizontal = HslNavDimens.Space16, vertical = HslNavDimens.Space4),
        ) {
            HslNavListRow(
                title = "Hakaniemi",
                subtitle = "Station · Kallio & Sörnäinen",
                leading = { HslNavCheckbox(checked = true, onCheckedChange = null) },
                trailing = {
                    HslNavTabularText(
                        text = "New · +10 XP",
                        style = MaterialTheme.typography.labelMedium,
                        color = HslNavTheme.colors.accentOnSoft,
                    )
                },
            )
            HslNavListRow(
                title = "Kallion virastotalo",
                subtitle = "Stop · Excluded",
                muted = true,
                showTopDivider = true,
                leading = { HslNavCheckbox(checked = false, onCheckedChange = null) },
                trailing = {
                    Text(
                        text = "Skipped",
                        style = MaterialTheme.typography.labelMedium,
                        color = HslNavTheme.colors.inkMuted,
                    )
                },
            )
        }
    }
}
