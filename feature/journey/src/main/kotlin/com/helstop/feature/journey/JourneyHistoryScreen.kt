package com.helstop.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopHairlineDivider
import com.helstop.core.designsystem.HelStopRouteBadge
import com.helstop.core.designsystem.HelStopStoneShape
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.HelStopXpPill
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.designsystem.rememberIsLoadingSlow
import com.helstop.core.designsystem.statusBarProtection
import com.helstop.core.model.TransitMode

@Composable
internal fun JourneyHistoryRoute(
    onOpenJourney: (String) -> Unit,
    onGoToExplore: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JourneyHistoryScreen(
        uiState = uiState,
        onOpenJourney = onOpenJourney,
        onGoToExplore = onGoToExplore,
        onRetry = viewModel::onRetry,
        modifier = modifier,
    )
}

@Composable
internal fun JourneyHistoryScreen(
    uiState: JourneyHistoryUiState,
    onOpenJourney: (String) -> Unit,
    onGoToExplore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HelStopTheme.colors.canvas)
            .statusBarProtection(HelStopTheme.colors.canvas)
            // The bottom bar below this screen already covers the bottom inset.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        if (uiState is JourneyHistoryUiState.Content && uiState.journeys.isNotEmpty()) {
            JourneyList(journeys = uiState.journeys, onOpenJourney = onOpenJourney)
            return@Column
        }
        ScreenTitle(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(start = HelStopDimens.Space20, top = HelStopDimens.Space20, end = HelStopDimens.Space20),
        )
        when (uiState) {
            JourneyHistoryUiState.Loading -> if (rememberIsLoadingSlow()) LoadingRows()
            JourneyHistoryUiState.Error -> JourneyLoadError(title = "Your journeys didn’t load", onRetry = onRetry)
            is JourneyHistoryUiState.Content -> NoJourneys(onGoToExplore = onGoToExplore)
        }
    }
}

@Composable
private fun ScreenTitle(modifier: Modifier = Modifier) {
    Text(
        text = "Journeys",
        style = MaterialTheme.typography.headlineSmall,
        color = HelStopTheme.colors.inkPrimary,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun JourneyList(
    journeys: List<JourneyHistoryItem>,
    onOpenJourney: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dates = rememberJourneyDates()
    val months = remember(journeys, dates) { journeys.groupBy { dates.month(it.startedAtEpochMillis) } }
    val listState = rememberLazyListState()
    val topJourneyId = journeys.first().id
    var previousTopJourneyId by remember { mutableStateOf(topJourneyId) }
    LaunchedEffect(topJourneyId) {
        // The list keeps its place by key, so a new journey would stay hidden above it.
        if (topJourneyId != previousTopJourneyId && listState.firstVisibleItemIndex <= LastIndexNearTop) {
            listState.scrollToItem(0)
        }
        previousTopJourneyId = topJourneyId
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = HelStopDimens.Space20,
            top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + HelStopDimens.Space20,
            end = HelStopDimens.Space20,
            bottom = HelStopDimens.Space20,
        ),
    ) {
        item(key = "title", contentType = "title") { ScreenTitle() }
        months.forEach { (month, journeysOfMonth) ->
            item(key = month, contentType = "month") {
                Text(
                    text = month,
                    style = MaterialTheme.typography.labelMedium,
                    color = HelStopTheme.colors.inkMuted,
                    modifier = Modifier
                        .padding(top = 18.dp, bottom = 2.dp)
                        .semantics { heading() },
                )
            }
            items(items = journeysOfMonth, key = JourneyHistoryItem::id, contentType = { "journey" }) { journey ->
                JourneyRow(journey = journey, dates = dates, onClick = { onOpenJourney(journey.id) })
            }
        }
    }
}

@Composable
private fun JourneyRow(
    journey: JourneyHistoryItem,
    dates: JourneyDates,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLargeText = isLargeText()
    Column(modifier = modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(
            modifier = Modifier.padding(vertical = HelStopDimens.Space12),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isLargeText) JourneyBadge(rides = journey.rides)
            Column(modifier = Modifier.weight(1f)) {
                JourneyRowText(journey = journey, dates = dates)
                if (isLargeText) {
                    Spacer(modifier = Modifier.height(6.dp))
                    XpPill(journey)
                }
            }
            if (!isLargeText) XpPill(journey)
        }
        HelStopHairlineDivider()
    }
}

@Composable
private fun JourneyRowText(journey: JourneyHistoryItem, dates: JourneyDates, modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
    val stops = if (journey.stopCount == 1) "1 stop" else "${journey.stopCount} stops"
    Column(modifier = modifier) {
        // Large text leaves out the badge, which names the rides for screen readers.
        val spokenRides = if (isLargeText()) journey.rides.spokenText() else ""
        Text(
            text = journey.title,
            style = MaterialTheme.typography.labelLarge,
            color = colors.inkPrimary,
            modifier = Modifier.semantics {
                if (spokenRides.isNotEmpty()) contentDescription = "$spokenRides, ${journey.title}"
            },
        )
        Text(
            text = "${dates.day(journey.startedAtEpochMillis)} · $stops",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
        if (journey.foundText != null) {
            Text(
                text = journey.foundText,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.actionOnSoft,
            )
        }
    }
}

@Composable
private fun XpPill(journey: JourneyHistoryItem) = HelStopXpPill(text = "+${journey.xpEarned} XP")

@Composable
private fun NoJourneys(onGoToExplore: () -> Unit, modifier: Modifier = Modifier) {
    JourneyMessage(
        title = "Your first journey goes here",
        text = "Each one keeps its rides, its stops, and what you found.",
        actionText = "Go to Explore",
        onAction = onGoToExplore,
        modifier = modifier,
    ) {
        // Examples of what the badges of the rows will show.
        HelStopRouteBadge(mode = TransitMode.TRAM, routeName = "3")
        HelStopRouteBadge(mode = TransitMode.METRO, routeName = "M1")
        HelStopRouteBadge(mode = TransitMode.FERRY, routeName = "19")
    }
}

@Composable
private fun LoadingRows(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(start = HelStopDimens.Space20, top = HelStopDimens.Space20, end = HelStopDimens.Space20)
            .semantics { contentDescription = "Loading your journeys" },
    ) {
        repeat(LoadingRowCount) {
            Row(
                modifier = Modifier.padding(vertical = HelStopDimens.Space12),
                horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HelStopStoneShape(modifier = Modifier.size(44.dp), radius = HelStopDimens.RadiusCardInner)
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    HelStopStoneShape(modifier = Modifier.size(200.dp, 13.dp))
                    HelStopStoneShape(modifier = Modifier.size(120.dp, 13.dp))
                }
            }
            HelStopHairlineDivider()
        }
    }
}

private const val LoadingRowCount = 6

/** The title, the first month, and the first two rows. */
private const val LastIndexNearTop = 3
