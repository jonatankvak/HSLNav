package com.helstop.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIconBadge
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopPrimaryButton
import com.helstop.core.designsystem.HelStopStoneShape
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.designsystem.rememberIsLoadingSlow

/** Stone shapes in place of the level and the cards. A short load shows nothing, so it does not flash. */
@Composable
internal fun ProfileLoading(modifier: Modifier = Modifier) {
    if (rememberIsLoadingSlow()) LoadingShapes(modifier)
}

@Composable
internal fun LoadingShapes(modifier: Modifier = Modifier) {
    val columns = if (isLargeText()) 1 else 2
    Column(modifier = modifier.semantics { contentDescription = "Loading your progress" }) {
        LoadingLevel()
        Spacer(modifier = Modifier.height(HelStopDimens.Space20))
        HelStopStoneShape(Modifier.size(width = 260.dp, height = 20.dp))
        Spacer(modifier = Modifier.height(HelStopDimens.Space32))
        HelStopStoneShape(Modifier.size(width = 110.dp, height = 18.dp))
        repeat(LOADING_ROWS) {
            Row(
                modifier = Modifier.padding(top = HelStopDimens.Space12),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            ) {
                repeat(columns) {
                    HelStopStoneShape(
                        Modifier.weight(1f).height(TerritoryCardMinHeight),
                        radius = TerritoryCardRadius,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingLevel(modifier: Modifier = Modifier) {
    if (isLargeText()) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
            HelStopStoneShape(Modifier.size(LargeTextLevelEmblemSize), radius = LargeTextLevelEmblemSize / 2)
            LoadingLevelProgress()
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HelStopStoneShape(Modifier.size(LevelEmblemSize), radius = LevelEmblemSize / 2)
            LoadingLevelProgress()
        }
    }
}

@Composable
private fun LoadingLevelProgress(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space20)) {
        HelStopStoneShape(Modifier.size(width = 120.dp, height = 22.dp))
        HelStopStoneShape(Modifier.fillMaxWidth().height(LevelTrackHeight))
    }
}

private const val LOADING_ROWS = 3

@Composable
internal fun ProfileError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(top = HelStopDimens.Space24),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HelStopIconBadge(icon = HelStopIcons.Alert)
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
