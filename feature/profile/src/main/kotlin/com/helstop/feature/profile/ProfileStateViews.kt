package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopTheme
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private val LoadingDelay = 300.milliseconds

/** Stone shapes in place of the level and the cards. A short load shows nothing, so it does not flash. */
@Composable
internal fun ProfileLoading(modifier: Modifier = Modifier) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LoadingDelay)
        isSlow = true
    }
    if (isSlow) LoadingShapes(modifier)
}

@Composable
internal fun LoadingShapes(modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics { contentDescription = "Loading your progress" }) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StoneShape(Modifier.size(LevelEmblemSize), CircleShape)
            Column(verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space20)) {
                StoneShape(Modifier.size(width = 120.dp, height = 22.dp))
                StoneShape(Modifier.fillMaxWidth().height(LevelTrackHeight))
            }
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space20))
        StoneShape(Modifier.size(width = 260.dp, height = 20.dp))
        Spacer(modifier = Modifier.height(HelStopDimens.Space32))
        StoneShape(Modifier.size(width = 110.dp, height = 18.dp))
        repeat(LOADING_ROWS) {
            Row(
                modifier = Modifier.padding(top = HelStopDimens.Space12),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            ) {
                repeat(2) {
                    StoneShape(
                        Modifier.weight(1f).height(TerritoryCardMinHeight),
                        RoundedCornerShape(TerritoryCardRadius),
                    )
                }
            }
        }
    }
}

private const val LOADING_ROWS = 3

@Composable
private fun StoneShape(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(9.dp)) {
    Spacer(modifier = modifier.background(HelStopTheme.colors.surfaceSubtle, shape))
}

@Composable
internal fun ProfileError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    val badgeShape = RoundedCornerShape(HelStopDimens.RadiusCardInner)
    Column(
        modifier = modifier.fillMaxWidth().padding(top = HelStopDimens.Space24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(colors.surfaceSubtle, badgeShape)
                .border(HelStopDimens.BorderStrong, colors.borderStrong, badgeShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = HelStopIcons.Alert,
                contentDescription = null,
                tint = colors.inkPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(HelStopDimens.Space12))
        Text(
            text = "Your progress didn't load",
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(HelStopDimens.Space4))
        Text(
            text = "If it keeps happening, restart the app.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(HelStopDimens.Space16))
        HelStopPrimaryButton(text = "Try again", onClick = onRetry, modifier = Modifier.fillMaxWidth())
    }
}
