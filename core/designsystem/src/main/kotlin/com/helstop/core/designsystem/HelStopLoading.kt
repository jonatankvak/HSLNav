package com.helstop.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** A stone shape in place of something that is still loading. */
@Composable
fun HelStopStoneShape(modifier: Modifier = Modifier, radius: Dp = StoneRadius) {
    Spacer(modifier = modifier.background(HelStopTheme.colors.surfaceSubtle, RoundedCornerShape(radius)))
}

/** False for the first moment, so that a short load does not flash its loading state. */
@Composable
fun rememberIsLoadingSlow(): Boolean {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LoadingDelay)
        isSlow = true
    }
    return isSlow
}

private val LoadingDelay = 300.milliseconds
private val StoneRadius = 7.dp
