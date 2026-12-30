package com.proj.hslnav.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.designsystem.statusBarProtection
import com.proj.hslnav.core.model.JourneyHistoryEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun JourneyHistoryRoute(
    onOpenJourney: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JourneyHistoryScreen(
        uiState = uiState,
        onOpenJourney = onOpenJourney,
        onRetry = viewModel::onRetry,
        modifier = modifier,
    )
}

@Composable
internal fun JourneyHistoryScreen(
    uiState: JourneyHistoryUiState,
    onOpenJourney: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val entries = (uiState as? JourneyHistoryUiState.Content)?.entries.orEmpty()
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    val dateTimeFormatter = remember(locale, zoneId) {
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .withZone(zoneId)
    }
    val listState = rememberLazyListState()
    val topJourneyId = entries.firstOrNull()?.journey?.id
    var previousTopJourneyId by remember { mutableStateOf(topJourneyId) }
    LaunchedEffect(topJourneyId) {
        val hasNewTopJourney = topJourneyId != null &&
            previousTopJourneyId != null &&
            topJourneyId != previousTopJourneyId
        if (hasNewTopJourney && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
        previousTopJourneyId = topJourneyId
    }

    val layoutDirection = LocalLayoutDirection.current
    // The bottom bar below this screen already covers the bottom inset.
    val insets = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        .asPaddingValues()

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(HslNavTheme.colors.canvas)
            .statusBarProtection(HslNavTheme.colors.canvas),
        contentPadding = PaddingValues(
            start = insets.calculateStartPadding(layoutDirection) + HslNavDimens.Space20,
            top = insets.calculateTopPadding() + HslNavDimens.Space20,
            end = insets.calculateEndPadding(layoutDirection) + HslNavDimens.Space20,
            bottom = HslNavDimens.Space20,
        ),
    ) {
        item(key = "header", contentType = "header") {
            JourneyScreenHeader(
                title = "Journey history",
                subtitle = when (uiState) {
                    JourneyHistoryUiState.Loading -> "Loading your journeys…"
                    JourneyHistoryUiState.Error -> "Your journeys could not be loaded. Please try again."
                    is JourneyHistoryUiState.Content -> when (entries.size) {
                        0 -> "No journeys yet. Start one on Explore and it will appear here."
                        1 -> "1 accepted journey"
                        else -> "${entries.size} accepted journeys"
                    }
                },
                modifier = Modifier.padding(bottom = HslNavDimens.Space20),
            )
        }
        if (uiState is JourneyHistoryUiState.Error) {
            item(key = "error_retry", contentType = "error_retry") {
                HslNavSecondaryButton(
                    text = "Retry",
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            items(
                items = entries,
                key = { it.journey.id },
                contentType = { "journey_history_row" },
            ) { entry ->
                JourneyHistoryRow(
                    entry = entry,
                    dateTimeFormatter = dateTimeFormatter,
                    onClick = { onOpenJourney(entry.journey.id) },
                )
            }
        }
    }
}

@Composable
private fun JourneyHistoryRow(
    entry: JourneyHistoryEntry,
    dateTimeFormatter: DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stopCount = entry.journey.visitedStops.size
    val stops = if (stopCount == 1) "1 stop" else "$stopCount stops"
    val formattedDate = remember(entry.journey.startedAtEpochMillis, dateTimeFormatter) {
        dateTimeFormatter.format(Instant.ofEpochMilli(entry.journey.startedAtEpochMillis))
    }
    HslNavListRow(
        title = entry.journey.title,
        subtitle = "$formattedDate · $stops",
        showBottomDivider = true,
        trailing = { HslNavXpPill(text = "+${entry.xpEarned} XP") },
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) {},
    )
}
