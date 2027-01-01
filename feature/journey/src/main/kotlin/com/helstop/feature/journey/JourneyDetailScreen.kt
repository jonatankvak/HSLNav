package com.helstop.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapIconButton
import com.helstop.core.designsystem.HelStopStoneShape
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.designsystem.rememberIsLoadingSlow
import com.helstop.core.maps.JourneyMap
import com.helstop.core.maps.JourneyMapData

@Composable
internal fun JourneyDetailRoute(
    journeyId: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyDetailViewModel =
        hiltViewModel<JourneyDetailViewModel, JourneyDetailViewModel.Factory> { it.create(journeyId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JourneyDetailScreen(uiState = uiState, onClose = onClose, onRetry = viewModel::onRetry, modifier = modifier)
}

/** @param mapContent gets null while the journey loads. */
@Composable
internal fun JourneyDetailScreen(
    uiState: JourneyDetailUiState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (JourneyMapData?) -> Unit = {
        JourneyMap(journey = it, hasTopStartButton = true, modifier = Modifier.fillMaxSize())
    },
) {
    Box(modifier = modifier.fillMaxSize().background(HelStopTheme.colors.canvas)) {
        if (uiState is JourneyDetailUiState.Error) {
            JourneyLoadError(
                title = "This journey didn’t load",
                onRetry = onRetry,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    // Room for the close button.
                    .padding(top = HelStopDimens.MinTouchTarget + HelStopDimens.Space16),
            )
        } else {
            val journey = uiState as? JourneyDetailUiState.Content
            if (journey != null || rememberIsLoadingSlow()) {
                BelowMap(map = { mapContent(journey?.map) }) {
                    if (journey != null) JourneyDetailList(journey) else LoadingDetails()
                }
            }
        }
        HelStopMapIconButton(
            icon = HelStopIcons.Close,
            contentDescription = "Close",
            onClick = onClose,
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                )
                .padding(HelStopDimens.Space16),
        )
    }
}

/** The map stays outside the [content], so moving it never scrolls the list. */
@Composable
private fun BelowMap(
    map: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // A phone on its side has no room for the whole height.
        val mapHeight = minOf(MapHeight, maxHeight / 2)
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(mapHeight)) { map() }
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HelStopDimens.BorderStrong)
                    .background(HelStopTheme.colors.borderStrong),
            )
            content()
        }
    }
}

@Composable
private fun JourneyDetailList(journey: JourneyDetailUiState.Content, modifier: Modifier = Modifier) {
    val dates = rememberJourneyDates()
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(
            start = HelStopDimens.Space20,
            top = HelStopDimens.Space16,
            end = HelStopDimens.Space20,
            bottom = HelStopDimens.Space24 + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item(contentType = "header") { JourneyDetailHeader(journey, dates) }
        if (journey.rewards.isNotEmpty()) {
            item(contentType = "gap") { Spacer(modifier = Modifier.height(HelStopDimens.Space8)) }
            items(items = journey.rewards, contentType = { "reward" }) { RewardRow(it) }
        }
        item(contentType = "gap") {
            Spacer(
                modifier = Modifier.height(
                    if (journey.rewards.isEmpty()) HelStopDimens.Space24 else HelStopDimens.Space16,
                ),
            )
        }
        journey.sections.forEach { section -> journeyLine(section, dates) }
    }
}

@Composable
private fun JourneyDetailHeader(journey: JourneyDetailUiState.Content, dates: JourneyDates) {
    val isLargeText = isLargeText()
    Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = journey.title,
                style = MaterialTheme.typography.headlineSmall,
                color = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = journey.summary(dates),
                style = MaterialTheme.typography.bodySmall,
                color = HelStopTheme.colors.inkSecondary,
            )
            if (isLargeText) HeaderXp(journey.xpEarned)
        }
        if (!isLargeText) HeaderXp(journey.xpEarned)
    }
}

@Composable
private fun HeaderXp(xpEarned: Int) = HelStopTabularText(
    text = "+$xpEarned XP",
    style = MaterialTheme.typography.headlineSmall,
    color = HelStopTheme.colors.inkPrimary,
)

@Composable
private fun RewardRow(reward: JourneyRewardLine, modifier: Modifier = Modifier) {
    val typography = MaterialTheme.typography
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier.padding(vertical = HelStopDimens.Space8),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = reward.text,
                style = typography.titleSmall,
                color = HelStopTheme.colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            HelStopTabularText(
                text = "+${reward.xp}",
                style = typography.labelLarge.copy(fontSize = typography.titleSmall.fontSize),
                color = HelStopTheme.colors.inkPrimary,
                // Alone, the number does not say what it counts.
                modifier = Modifier.semantics { contentDescription = "+${reward.xp} XP" },
            )
        }
        HelStopHairlineDivider()
    }
}

@Composable
private fun LoadingDetails(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = HelStopDimens.Space20, top = HelStopDimens.Space20, end = HelStopDimens.Space20)
            .semantics { contentDescription = "Loading your journey" },
    ) {
        HelStopStoneShape(modifier = Modifier.size(250.dp, 20.dp))
        Spacer(modifier = Modifier.height(HelStopDimens.Space12))
        HelStopStoneShape(modifier = Modifier.size(150.dp, 13.dp))
        Spacer(modifier = Modifier.height(31.dp))
        HelStopStoneShape(modifier = Modifier.fillMaxWidth().height(13.dp))
        Spacer(modifier = Modifier.height(21.dp))
        HelStopStoneShape(modifier = Modifier.fillMaxWidth().height(13.dp))
        Spacer(modifier = Modifier.height(41.dp))
        HelStopStoneShape(modifier = Modifier.size(32.dp), radius = 9.dp)
        listOf(200.dp, 170.dp, 210.dp).forEach { width ->
            HelStopStoneShape(modifier = Modifier.padding(start = 44.dp, top = 25.dp).size(width, 13.dp))
        }
    }
}

private fun JourneyDetailUiState.Content.summary(dates: JourneyDates): String {
    val length = if (isSimulated) "Simulated" else journeyDuration(finishedAtEpochMillis - startedAtEpochMillis)
    return "${dates.day(startedAtEpochMillis)}, ${dates.time(startedAtEpochMillis)} · $length"
}

private val MapHeight = 300.dp
