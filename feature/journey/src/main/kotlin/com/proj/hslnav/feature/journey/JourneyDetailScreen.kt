package com.proj.hslnav.feature.journey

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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavMapIconButton
import com.proj.hslnav.core.designsystem.HslNavModePill
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.HslNavXpPill
import com.proj.hslnav.core.maps.JourneyMap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
internal fun JourneyDetailRoute(
    journeyId: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyDetailViewModel =
        hiltViewModel<JourneyDetailViewModel, JourneyDetailViewModel.Factory> { it.create(journeyId) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    JourneyDetailScreen(uiState = uiState, onClose = onClose, modifier = modifier)
}

@Composable
internal fun JourneyDetailScreen(
    uiState: JourneyDetailUiState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (JourneyDetailUiState.Content) -> Unit = { JourneyDetailMap(it) },
) {
    Box(modifier = modifier.fillMaxSize().background(HslNavTheme.colors.canvas)) {
        when (uiState) {
            JourneyDetailUiState.Loading -> JourneyDetailMessage(
                title = "Journey",
                subtitle = "Loading your journey…",
            )
            JourneyDetailUiState.Error -> JourneyDetailMessage(
                title = "Journey unavailable",
                subtitle = "This journey could not be loaded. Close it and try again.",
            )
            is JourneyDetailUiState.Content -> Column {
                // The map stays outside the list, so moving it never scrolls the list.
                Box(modifier = Modifier.weight(MapWeight)) { mapContent(uiState) }
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HslNavDimens.BorderStrong)
                        .background(HslNavTheme.colors.borderStrong),
                )
                JourneyDetailList(journey = uiState, modifier = Modifier.weight(1f - MapWeight))
            }
        }
        HslNavMapIconButton(
            icon = HslNavIcons.Close,
            contentDescription = "Close",
            onClick = onClose,
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                )
                .padding(HslNavDimens.Space16),
        )
    }
}

@Composable
private fun JourneyDetailMessage(title: String, subtitle: String, modifier: Modifier = Modifier) {
    JourneyScreenLayout(modifier = modifier) {
        // Room for the close button.
        Spacer(modifier = Modifier.height(HslNavDimens.MinTouchTarget))
        JourneyScreenHeader(title = title, subtitle = subtitle)
    }
}

@Composable
private fun JourneyDetailMap(journey: JourneyDetailUiState.Content, modifier: Modifier = Modifier) {
    val insets = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // The close button must not cover the journey. A low map has more room beside the button.
        val isLow = maxWidth > maxHeight * LOW_MAP_RATIO
        val besideButton = if (isLow) CloseButtonSpace else 0.dp
        val isLeftToRight = direction == LayoutDirection.Ltr
        JourneyMap(
            trail = journey.trail,
            stops = journey.mapStops,
            fitPadding = DpRect(
                left = insets.calculateLeftPadding(direction) + HslNavDimens.Space24 +
                    if (isLeftToRight) besideButton else 0.dp,
                top = insets.calculateTopPadding() + HslNavDimens.Space24 +
                    if (isLow) 0.dp else CloseButtonSpace,
                right = insets.calculateRightPadding(direction) + HslNavDimens.Space24 +
                    if (isLeftToRight) 0.dp else besideButton,
                // A low map has no room to spare, and the credits cover only one corner of it.
                bottom = HslNavDimens.Space24 + if (isLow) 0.dp else MapCreditsSpace,
            ),
            modifier = Modifier
                .fillMaxSize()
                // The list below the map is what reaches the navigation bar.
                .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .semantics { contentDescription = "Map of the journey with ${stopCount(journey.stops.size)}" },
        )
    }
}

@Composable
private fun JourneyDetailList(journey: JourneyDetailUiState.Content, modifier: Modifier = Modifier) {
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    val times = remember(locale, zoneId) { JourneyTimes(locale, zoneId) }
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(
            start = HslNavDimens.Space20,
            top = HslNavDimens.Space16,
            end = HslNavDimens.Space20,
            bottom = HslNavDimens.Space16 +
                WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item(contentType = "header") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
                verticalAlignment = Alignment.Top,
            ) {
                JourneyScreenHeader(
                    title = journey.title,
                    subtitle = times.summary(journey),
                    modifier = Modifier.weight(1f),
                )
                HslNavXpPill(text = "+${journey.xpEarned} XP")
            }
        }
        rides(journey.rides, times)
        stops(journey.stops, times)
    }
}

private fun LazyListScope.rides(rides: List<JourneyDetailRide>, times: JourneyTimes) {
    if (rides.isEmpty()) return
    item(contentType = "section") { DetailSection(if (rides.size == 1) "1 ride" else "${rides.size} rides") }
    items(items = rides, contentType = { "ride" }) { ride ->
        HslNavListRow(
            title = range(ride.fromName, ride.toName, separator = " – "),
            subtitle = "${ride.routeName ?: "Vehicle not known"} · " +
                range(times.time(ride.boardedAtEpochMillis), times.time(ride.exitedAtEpochMillis), separator = "–"),
            maxLines = RowMaxLines,
            showBottomDivider = true,
            leading = ride.mode?.let { mode -> { HslNavModePill(mode) } },
            modifier = Modifier.semantics(mergeDescendants = true) {},
        )
    }
}

private fun LazyListScope.stops(stops: List<JourneyDetailStop>, times: JourneyTimes) {
    item(contentType = "section") { DetailSection(stopCount(stops.size)) }
    items(items = stops, contentType = { "stop" }) { stop ->
        HslNavListRow(
            title = stop.name,
            maxLines = RowMaxLines,
            showBottomDivider = true,
            trailing = {
                HslNavTabularText(
                    text = times.time(stop.visitedAtEpochMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = HslNavTheme.colors.inkSecondary,
                )
            },
            modifier = Modifier.semantics(mergeDescendants = true) {},
        )
    }
}

@Composable
private fun DetailSection(title: String) {
    SectionTitle(title, modifier = Modifier.padding(top = HslNavDimens.Space20, bottom = HslNavDimens.Space4))
}

/** On an unknown vehicle, sometimes only one **Stop** is certain. */
private fun range(from: String, to: String, separator: String) = if (from == to) from else "$from$separator$to"

private fun stopCount(count: Int) = if (count == 1) "1 stop" else "$count stops"

private class JourneyTimes(locale: Locale, zoneId: ZoneId) {
    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(zoneId)
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zoneId)

    fun time(epochMillis: Long): String = time.format(Instant.ofEpochMilli(epochMillis))

    fun summary(journey: JourneyDetailUiState.Content): String = listOf(
        dateTime.format(Instant.ofEpochMilli(journey.startedAtEpochMillis)),
        if (journey.isSimulated) {
            "Simulated"
        } else {
            journeyDuration(journey.finishedAtEpochMillis - journey.startedAtEpochMillis)
        },
    ).joinToString(" · ")
}

internal fun journeyDuration(millis: Long): String {
    val minutes = (millis / MillisPerMinute).coerceAtLeast(1)
    val hours = minutes / MinutesPerHour
    return if (hours == 0L) "$minutes min" else "$hours h ${minutes % MinutesPerHour} min"
}

private const val MapWeight = 0.45f

/** Large text needs the room, because names and times are shown nowhere else. */
private const val RowMaxLines = 5

/** In portrait the map is about square. */
private const val LOW_MAP_RATIO = 1.5f

/** What the close button takes up beyond the usual space around the journey. */
private val CloseButtonSpace = HslNavDimens.MinTouchTarget + HslNavDimens.TactileLip

/** The map credits along the bottom edge. */
private val MapCreditsSpace = 40.dp
private const val MillisPerMinute = 60_000L
private const val MinutesPerHour = 60L
