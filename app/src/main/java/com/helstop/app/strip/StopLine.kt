package com.helstop.app.strip

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.helstop.app.R
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.designsystem.HelStopTheme

// Where the line has its parts, as shares of its width. They say nothing about real distances.
private const val PASSED_STOP = 0.08f
private const val VEHICLE = 0.44f
private const val NEXT_STOP = 0.62f
private const val LATER_STOP = 0.92f

private val TrackWidth = 6.dp
private val StopSize = 16.dp
private val LaterStopSize = 11.dp

/** How many stops of this **Ride** are behind the player, and that the next one is ahead. */
@Composable
internal fun StopLine(
    riding: OngoingJourneyStatus.Riding,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val rideColor = riding.mode?.let { colors.modeColors(it).fill } ?: colors.action
    val passed = pluralStringResource(R.plurals.strip_stops_passed, riding.passedStopCount, riding.passedStopCount)
    val hasNextStop = riding.nextStopName != null && !riding.isOffline

    Column(
        // The title already names the next stop.
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = passed },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(StopSize),
        ) {
            drawTrack(color = colors.hairline, end = 1f)
            drawTrack(color = rideColor, end = VEHICLE)
            drawStop(PASSED_STOP, StopSize, fill = rideColor, border = colors.borderStrong, borderWidth = 2.5.dp)
            if (hasNextStop) {
                drawStop(NEXT_STOP, StopSize, fill = colors.surface, border = colors.borderStrong, borderWidth = 2.5.dp)
            }
            drawStop(
                LATER_STOP,
                LaterStopSize,
                fill = colors.surface,
                border = colors.undiscoveredPin,
                borderWidth = 2.dp,
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            val labelWidth = 2 * (NEXT_STOP - 0.5f)
            Text(
                text = passed,
                modifier = Modifier.weight(0.5f),
                style = MaterialTheme.typography.labelMedium,
                color = colors.inkSecondary,
            )
            if (hasNextStop) {
                Text(
                    text = stringResource(R.string.strip_next_stop),
                    modifier = Modifier.weight(labelWidth),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkPrimary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.weight(0.5f - labelWidth))
            }
        }
    }
}

private fun DrawScope.drawTrack(color: Color, end: Float) {
    val radius = TrackWidth.toPx() / 2
    drawLine(
        color = color,
        start = Offset(radius, center.y),
        end = Offset(size.width * end - radius, center.y),
        strokeWidth = TrackWidth.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawStop(at: Float, diameter: Dp, fill: Color, border: Color, borderWidth: Dp) {
    val stop = Offset(size.width * at, center.y)
    drawCircle(color = border, radius = diameter.toPx() / 2, center = stop)
    drawCircle(color = fill, radius = diameter.toPx() / 2 - borderWidth.toPx(), center = stop)
}
