package com.helstop.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.model.TransitMode

/** Transport Mode name for chips, pills, and list rows, where Commuter Rail is shortened to "Rail". */
val TransitMode.compactLabel: String
    get() = when (this) {
        TransitMode.METRO -> "Metro"
        TransitMode.TRAM -> "Tram"
        TransitMode.BUS -> "Bus"
        TransitMode.COMMUTER_RAIL -> "Rail"
        TransitMode.FERRY -> "Ferry"
        TransitMode.OTHER -> "Other"
    }

/** Canonical Transport Mode name from `GLOSSARY.md`, for places with room to spell it out. */
val TransitMode.fullLabel: String
    get() = when (this) {
        TransitMode.COMMUTER_RAIL -> "Commuter Rail"
        else -> compactLabel
    }

internal val TransitMode.badgeCode: String
    get() = when (this) {
        TransitMode.METRO -> "M"
        TransitMode.TRAM -> "T"
        TransitMode.BUS -> "B"
        TransitMode.COMMUTER_RAIL -> "R"
        TransitMode.FERRY -> "F"
        TransitMode.OTHER -> "H"
    }

/** Solid mode-colored pill with an ink border that names one Transport Mode. */
@Composable
fun HelStopModePill(
    mode: TransitMode,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val modeColors = colors.modeColors(mode)
    Text(
        text = mode.compactLabel,
        style = MaterialTheme.typography.labelMedium,
        color = modeColors.onFill,
        modifier = modifier
            .background(modeColors.fill, CircleShape)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape)
            .padding(horizontal = HelStopDimens.Space8, vertical = HelStopDimens.Space4),
    )
}

/**
 * Square one-letter badge for a stop's main Transport Mode. It is hidden from accessibility
 * services, so the text beside it must name the mode.
 *
 * @param large whether it leads a panel row (`48.dp`) instead of a list row.
 * @param filled false leaves the badge hollow, for a stop that the player has not discovered yet.
 */
@Composable
fun HelStopModeBadge(
    mode: TransitMode,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    filled: Boolean = true,
) {
    val colors = HelStopTheme.colors
    val modeColors = colors.modeColors(mode)
    val shape = RoundedCornerShape(if (large) HelStopDimens.RadiusCardInner else 10.dp)
    val codeStyle = if (large) {
        MaterialTheme.typography.titleLarge
    } else {
        MaterialTheme.typography.labelSmall.copy(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            lineHeight = 14.sp,
        )
    }
    Box(
        modifier = modifier
            .size(if (large) HelStopDimens.PanelBadgeSize else 34.dp)
            .background(if (filled) modeColors.fill else colors.surface, shape)
            .border(HelStopDimens.BorderStrong, colors.borderStrong, shape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mode.badgeCode,
            style = codeStyle,
            color = if (filled) modeColors.onFill else modeColors.onSoft,
            maxLines = 1,
        )
    }
}
