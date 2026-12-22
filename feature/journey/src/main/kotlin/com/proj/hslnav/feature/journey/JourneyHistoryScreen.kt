package com.proj.hslnav.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.model.JourneyHistoryEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun JourneyHistoryRoute(
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JourneyHistoryScreen(uiState = uiState, onStartJourney = onStartJourney, modifier = modifier)
}

@Composable
internal fun JourneyHistoryScreen(
    uiState: JourneyHistoryUiState,
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = (uiState as? JourneyHistoryUiState.Content)?.entries.orEmpty()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HslNavTheme.colors.canvas)
            // The bottom bar below this screen already covers the bottom inset.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = HslNavDimens.Space20),
    ) {
        JourneyScreenHeader(
            title = "Journey history",
            subtitle = when (uiState) {
                JourneyHistoryUiState.Loading -> "Loading your journeys…"
                JourneyHistoryUiState.Error -> "Your journeys could not be loaded. Open this tab again to retry."
                is JourneyHistoryUiState.Content -> when (entries.size) {
                    0 -> "No journeys yet. Your accepted journeys will appear here."
                    1 -> "1 accepted journey"
                    else -> "${entries.size} accepted journeys"
                }
            },
            modifier = Modifier.padding(vertical = HslNavDimens.Space20),
        )
        LazyColumn(modifier = Modifier.weight(1f)) {
            // Without keys, the list stays at the top when a new journey is added there.
            items(entries) { JourneyHistoryRow(it) }
        }
        HslNavPrimaryButton(
            text = "Start journey",
            onClick = onStartJourney,
            trailingIcon = HslNavIcons.ArrowForward,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = HslNavDimens.Space12),
        )
    }
}

@Composable
private fun JourneyHistoryRow(entry: JourneyHistoryEntry, modifier: Modifier = Modifier) {
    val stopCount = entry.journey.visitedStops.size
    val stops = if (stopCount == 1) "1 stop" else "$stopCount stops"
    HslNavListRow(
        title = entry.journey.title,
        subtitle = "${formatDateTime(entry.journey.startedAtEpochMillis)} · $stops",
        showBottomDivider = true,
        trailing = { HslNavXpPill(text = "+${entry.xpEarned} XP") },
        modifier = modifier.semantics(mergeDescendants = true) {},
    )
}

private fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(epochMillis))
