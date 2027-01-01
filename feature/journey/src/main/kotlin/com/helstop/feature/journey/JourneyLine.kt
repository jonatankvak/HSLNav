package com.helstop.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopBadgeSize
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopRouteBadge
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.isLargeText

/**
 * One ride and its **Stops** along a line in its mode color (`DESIGN.md` §7.5). Every row draws its own
 * part of the line, so the rows must not have space between them.
 */
internal fun LazyListScope.journeyLine(section: JourneyDetailSection, dates: JourneyDates) {
    if (section.changeMillis != null) {
        item(contentType = "change") { ChangeRow(section.changeMillis) }
    }
    if (section.ride != null) {
        item(contentType = "ride") { RideHeader(section.ride) }
    }
    // No keys: a journey can visit a stop twice, and duplicate keys crash.
    itemsIndexed(items = section.stops, contentType = { _, _ -> "stop" }) { index, stop ->
        StopRow(
            stop = stop,
            time = dates.time(stop.visitedAtEpochMillis),
            lineColor = lineColor(section.ride),
            // The line comes down from the badge, which large text leaves out.
            startsLine = index == 0 && (section.ride == null || isLargeText()),
            endsLine = index == section.stops.lastIndex,
        )
    }
}

@Composable
private fun lineColor(ride: JourneyRideLabel?): Color {
    val colors = HelStopTheme.colors
    return ride?.mode?.let { colors.modeColors(it).fill } ?: colors.undiscoveredPin
}

@Composable
private fun RideHeader(ride: JourneyRideLabel, modifier: Modifier = Modifier) {
    val isLargeText = isLargeText()
    val lineModifier = if (isLargeText) Modifier else Modifier.line(lineColor(ride), top = { BadgeCenter.toPx() })
    Row(modifier = modifier.fillMaxWidth().then(lineModifier)) {
        if (!isLargeText) {
            HelStopRouteBadge(mode = ride.mode, routeName = ride.routeName, size = HelStopBadgeSize.Medium)
            Spacer(modifier = Modifier.width(HelStopDimens.Space12))
        }
        Box(
            modifier = Modifier.padding(bottom = HelStopDimens.Space8).heightIn(min = TrackWidth),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = ride.name,
                style = MaterialTheme.typography.titleMedium,
                color = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
    }
}

@Composable
private fun StopRow(
    stop: JourneyDetailStop,
    time: String,
    lineColor: Color,
    startsLine: Boolean,
    endsLine: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .line(
                color = lineColor,
                top = { if (startsLine) size.height / 2 else 0f },
                bottom = { if (endsLine) size.height / 2 else size.height },
            )
            .heightIn(min = StopRowHeight)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StopDot(isNew = stop.isNew)
        Spacer(modifier = Modifier.width(HelStopDimens.Space12))
        if (isLargeText()) StopTextBelow(stop, time) else StopTextBeside(stop, time)
    }
}

@Composable
private fun StopDot(isNew: Boolean, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    Box(modifier = modifier.width(TrackWidth), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .size(if (isNew) NewDotSize else KnownDotSize)
                .background(if (isNew) colors.reward else colors.surface, CircleShape)
                .border(DotOutlineWidth, colors.borderStrong, CircleShape),
        )
    }
}

@Composable
private fun StopTextBeside(stop: JourneyDetailStop, time: String) {
    val colors = HelStopTheme.colors
    Row(
        modifier = Modifier.padding(vertical = HelStopDimens.Space8),
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StopName(stop, modifier = Modifier.weight(1f, fill = false))
            if (stop.isNew) NewPill()
        }
        HelStopTabularText(text = time, style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
    }
}

@Composable
private fun StopTextBelow(stop: JourneyDetailStop, time: String) {
    val colors = HelStopTheme.colors
    Column(modifier = Modifier.padding(vertical = HelStopDimens.Space8)) {
        StopName(stop)
        HelStopTabularText(
            text = if (stop.isNew) "$time · New" else time,
            style = MaterialTheme.typography.bodySmall,
            color = if (stop.isNew) colors.rewardOnSoft else colors.inkSecondary,
        )
    }
}

@Composable
private fun StopName(stop: JourneyDetailStop, modifier: Modifier = Modifier) {
    Text(
        text = stop.name,
        style = MaterialTheme.typography.titleSmall,
        color = HelStopTheme.colors.inkPrimary,
        modifier = modifier,
    )
}

@Composable
private fun NewPill(modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    Text(
        text = "New",
        style = MaterialTheme.typography.labelMedium,
        color = colors.rewardOnSoft,
        modifier = modifier
            .background(colors.rewardSoft, CircleShape)
            .padding(horizontal = HelStopDimens.Space8, vertical = 1.dp),
    )
}

@Composable
private fun ChangeRow(changeMillis: Long, modifier: Modifier = Modifier) {
    Text(
        text = "Changed · ${journeyDuration(changeMillis)}",
        style = MaterialTheme.typography.bodySmall,
        color = HelStopTheme.colors.inkMuted,
        modifier = modifier.padding(
            start = TrackWidth + HelStopDimens.Space12,
            top = 3.dp,
            bottom = 3.dp + HelStopDimens.Space12,
        ),
    )
}

/** Draws the line of a ride behind a row, through the middle of its track. */
private fun Modifier.line(
    color: Color,
    top: DrawScope.() -> Float,
    bottom: DrawScope.() -> Float = { size.height },
): Modifier = drawBehind {
    val fromStart = (TrackWidth / 2).toPx()
    val x = if (layoutDirection == LayoutDirection.Ltr) fromStart else size.width - fromStart
    drawLine(color, start = Offset(x, top()), end = Offset(x, bottom()), strokeWidth = LineWidth.toPx())
}

private val TrackWidth = 32.dp
private val LineWidth = 6.dp
private val BadgeCenter = TrackWidth / 2
private val StopRowHeight = 38.dp
private val NewDotSize = 18.dp
private val KnownDotSize = 13.dp
private val DotOutlineWidth = 2.dp
