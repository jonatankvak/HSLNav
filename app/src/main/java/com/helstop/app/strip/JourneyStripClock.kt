package com.helstop.app.strip

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.helstop.core.data.ongoing.formatOngoingElapsed
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import kotlinx.coroutines.delay

private const val TICK_MILLIS = 1_000L

/** The pulsing live dot and the time since the start, such as "2:11" or "Tram 3 · 2:11 · next stop". */
@Composable
internal fun StripClock(
    startedAtEpochMillis: Long,
    color: Color,
    modifier: Modifier = Modifier,
    before: String? = null,
    after: String? = null,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(TICK_MILLIS)
        }
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot()
        HelStopTabularText(
            text = listOfNotNull(before, formatOngoingElapsed(nowMillis - startedAtEpochMillis), after)
                .joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
}

/** Reads the animation only while drawing, so the pulse never recomposes. */
@Composable
private fun LiveDot(modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotionEnabled()
    val alphaState: State<Float> = if (reducedMotion) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "LiveDotPulse").animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = HelStopMotion.LivePulseDurationMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "LiveDotAlpha",
        )
    }
    Box(
        modifier = modifier
            .size(HelStopDimens.LiveDotSize)
            .graphicsLayer { alpha = alphaState.value }
            .background(HelStopTheme.colors.live, CircleShape),
    )
}
