package com.helstop.feature.profile

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopColors
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopLineDrawingSize
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.isLargeText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val TerritoryCardMinHeight = 136.dp
internal val TerritoryCardRadius = HelStopDimens.RadiusButton

/** @param onGoToExplore offered before the first **Journey**, or null after it. */
@Composable
internal fun Territories(
    cards: List<TerritoryCardState>,
    onGoToExplore: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val formatDay = rememberDayFormat()
    val columns = if (isLargeText()) 1 else 2
    Column(modifier = modifier) {
        SectionTitle("Territories")
        if (onGoToExplore != null) {
            Text(
                text = "Ride somewhere to explore your first one.",
                style = MaterialTheme.typography.bodyMedium,
                color = HelStopTheme.colors.inkSecondary,
            )
            Spacer(modifier = Modifier.height(HelStopDimens.Space12))
            HelStopPrimaryButton(
                text = "Go to Explore",
                onClick = onGoToExplore,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(HelStopDimens.Space8))
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space8))
        Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
            cards.chunked(columns).forEach { row ->
                // Cards in a row are as tall as the tallest one.
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
                ) {
                    row.forEach { card ->
                        TerritoryCard(
                            state = card,
                            formatDay = formatDay,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TerritoryCard(
    state: TerritoryCardState,
    formatDay: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    val look = state.stage.look(HelStopTheme.colors)
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .territoryCardSurface(look, lipColor = HelStopTheme.colors.borderStrong)
            .defaultMinSize(minHeight = TerritoryCardMinHeight)
            .padding(horizontal = HelStopDimens.Space8, vertical = HelStopDimens.Space12),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = TerritoryDrawings.of(state.territoryId),
                contentDescription = null,
                tint = look.quiet,
                modifier = Modifier.size(HelStopLineDrawingSize),
            )
            Text(
                text = state.name,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = look.name,
                textAlign = TextAlign.Center,
            )
        }
        HelStopTabularText(
            text = state.status(formatDay),
            style = MaterialTheme.typography.labelMedium,
            color = look.quiet,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = HelStopDimens.Space8),
        )
    }
}

/** @param quiet color of the drawing and the status. */
private class CardLook(
    val fill: Color,
    val border: Color,
    val name: Color,
    val quiet: Color,
    val isDashed: Boolean,
    val hasLip: Boolean,
)

private fun TerritoryStage.look(colors: HelStopColors): CardLook = when (this) {
    TerritoryStage.Claimed -> CardLook(
        fill = colors.action,
        border = colors.borderStrong,
        name = colors.onAction,
        quiet = colors.onAction,
        isDashed = false,
        hasLip = true,
    )
    TerritoryStage.Explored, TerritoryStage.Started -> CardLook(
        fill = colors.rewardSoft,
        border = colors.borderStrong,
        name = colors.inkPrimary,
        quiet = colors.rewardOnSoft,
        isDashed = this == TerritoryStage.Started,
        hasLip = false,
    )
    TerritoryStage.NotStarted -> CardLook(
        fill = Color.Transparent,
        border = colors.undiscoveredPin,
        name = colors.inkPrimary,
        quiet = colors.inkMuted,
        isDashed = true,
        hasLip = false,
    )
}

/** The lip is drawn below the card, in the space between two rows. */
private fun Modifier.territoryCardSurface(look: CardLook, lipColor: Color): Modifier = drawWithCache {
    val radius = CornerRadius(TerritoryCardRadius.toPx())
    val lip = Offset(x = 0f, y = HelStopDimens.TactileLip.toPx())
    val strokeWidth = HelStopDimens.BorderStrong.toPx()
    val borderInset = Offset(strokeWidth / 2, strokeWidth / 2)
    val borderSize = Size(size.width - strokeWidth, size.height - strokeWidth)
    val borderRadius = CornerRadius(radius.x - strokeWidth / 2)
    val border = Stroke(
        width = strokeWidth,
        pathEffect = if (look.isDashed) {
            PathEffect.dashPathEffect(floatArrayOf(DashLength.toPx(), DashGap.toPx()))
        } else {
            null
        },
    )
    onDrawBehind {
        if (look.hasLip) drawRoundRect(color = lipColor, topLeft = lip, size = size, cornerRadius = radius)
        drawRoundRect(color = look.fill, cornerRadius = radius)
        drawRoundRect(
            color = look.border,
            topLeft = borderInset,
            size = borderSize,
            cornerRadius = borderRadius,
            style = border,
        )
    }
}

private val DashLength = 6.dp
private val DashGap = 4.dp

/** *6 Dec*, in the order and words of the player's language. */
@Composable
private fun rememberDayFormat(): (Long) -> String {
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    return remember(locale, zoneId) {
        val formatter = DateTimeFormatter
            .ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
            .withZone(zoneId);
        { epochMillis -> formatter.format(Instant.ofEpochMilli(epochMillis)) }
    }
}
