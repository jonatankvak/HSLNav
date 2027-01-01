package com.helstop.feature.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.maps.JourneyMapData
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.model.TransitMode

private const val Minute = 60_000L
private const val Day = 24 * 60 * Minute

/** 1 January 2027, 14:10 in Helsinki. */
private const val StartedAt = 1_798_805_400_000L

private val MetroRide = JourneyRideLabel(TransitMode.METRO, "M1")
private val TramRide = JourneyRideLabel(TransitMode.TRAM, "3")

/** Every kind of badge. */
private val Journeys = listOf(
    journey(0, "Rautatientori – Karhupuisto", listOf(MetroRide, TramRide), "4 new stops · Kallio & Sörnäinen explored"),
    journey(3, "Kauppatori – Suomenlinna", listOf(JourneyRideLabel(TransitMode.FERRY, "19")), "2 new stops"),
    journey(5, "Kaisaniemenkatu – Ylioppilastalo", listOf(TramRide), foundText = null),
    journey(10, "Pasila – Lauttasaari", listOf(MetroRide, TramRide, TramRide), "7 new stops · Pasila explored"),
    journey(12, "Töölön tori – Ooppera", listOf(JourneyRideLabel(TransitMode.TRAM, null)), "1 new stop"),
    journey(14, "Kamppi – Töölön halli", emptyList(), "6 new stops"),
)

private val Detail = JourneyDetailUiState.Content(
    title = "Rautatientori – Karhupuisto",
    isSimulated = false,
    startedAtEpochMillis = StartedAt,
    finishedAtEpochMillis = StartedAt + 22 * Minute,
    xpEarned = 105,
    rewards = listOf(
        JourneyRewardLine("4 new stops", 40),
        JourneyRewardLine("Kallio & Sörnäinen explored", 25),
        JourneyRewardLine("Discover 8 stops", 40),
    ),
    sections = listOf(
        JourneyDetailSection(
            ride = MetroRide,
            changeMillis = null,
            stops = listOf(
                JourneyDetailStop("Rautatientori", StartedAt, isNew = false),
                JourneyDetailStop("Helsingin yliopisto", StartedAt + 2 * Minute, isNew = true),
                JourneyDetailStop("Hakaniemi", StartedAt + 4 * Minute, isNew = true),
            ),
        ),
        JourneyDetailSection(
            ride = TramRide,
            changeMillis = 7 * Minute,
            stops = listOf(
                JourneyDetailStop("Hakaniemi", StartedAt + 11 * Minute, isNew = false),
                JourneyDetailStop("Kallion virastotalo", StartedAt + 15 * Minute, isNew = true),
                JourneyDetailStop("Karhupuisto", StartedAt + 22 * Minute, isNew = true),
            ),
        ),
    ),
    map = JourneyMapData(trail = JourneyTrail("preview", emptyList()), sections = emptyList(), locations = emptyList()),
)

private fun journey(daysAgo: Int, title: String, rides: List<JourneyRideLabel>, foundText: String?) =
    JourneyHistoryItem(
        id = title,
        title = title,
        startedAtEpochMillis = StartedAt - daysAgo * Day,
        rides = rides,
        stopCount = 5,
        foundText = foundText,
        xpEarned = 105,
    )

@Preview(name = "Journeys", heightDp = 844)
@Preview(name = "Journeys, large text", heightDp = 844, fontScale = 1.5f)
@Composable
private fun JourneysPreview() = HistoryPreview(JourneyHistoryUiState.Content(Journeys))

@Preview(name = "No journeys", heightDp = 760)
@Composable
private fun NoJourneysPreview() = HistoryPreview(JourneyHistoryUiState.Content(emptyList()))

@Preview(name = "Journeys did not load", heightDp = 760)
@Composable
private fun JourneysErrorPreview() = HistoryPreview(JourneyHistoryUiState.Error)

@Preview(name = "Details", heightDp = 1000)
@Preview(name = "Details, large text", heightDp = 1400, fontScale = 1.5f)
@Composable
private fun DetailPreview() = DetailPreview(Detail)

@Preview(name = "Details without rides", heightDp = 760)
@Composable
private fun DetailWithoutRidesPreview() = DetailPreview(
    Detail.copy(rewards = emptyList(), sections = listOf(Detail.sections.first().copy(ride = null))),
)

@Preview(name = "Details did not load", heightDp = 760)
@Composable
private fun DetailErrorPreview() = DetailPreview(JourneyDetailUiState.Error)

@Composable
private fun HistoryPreview(uiState: JourneyHistoryUiState) = HelStopTheme {
    JourneyHistoryScreen(uiState = uiState, onOpenJourney = {}, onGoToExplore = {}, onRetry = {})
}

@Composable
private fun DetailPreview(uiState: JourneyDetailUiState) = HelStopTheme {
    JourneyDetailScreen(
        uiState = uiState,
        onClose = {},
        onRetry = {},
        mapContent = { Spacer(Modifier.fillMaxSize().background(HelStopTheme.colors.surfaceSubtle)) },
    )
}
