package com.helstop.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopTheme

private const val Day = 24 * 60 * 60 * 1000L

/** 11 December 2026. */
private const val ClaimedAt = 1_796_990_400_000L

/** Every stage of a card, and a Territory without a drawing. */
private val Cards = listOf(
    TerritoryCardState("central-helsinki", "Central Helsinki", TerritoryStage.Claimed, 0, ClaimedAt),
    TerritoryCardState("suomenlinna-islands", "Suomenlinna & Islands", TerritoryStage.Explored, 0, ClaimedAt - 5 * Day),
    TerritoryCardState("west-helsinki", "West Helsinki", TerritoryStage.Started, 1, null),
    TerritoryCardState("vantaa", "Vantaa", TerritoryStage.NotStarted, 2, null),
    TerritoryCardState("new", "A new Territory with a long name", TerritoryStage.NotStarted, 3, null),
)

@Preview(name = "Territories")
@Preview(name = "Territories, large text", fontScale = 1.5f)
@Composable
private fun TerritoriesPreview() = HelStopTheme {
    Box(Modifier.background(HelStopTheme.colors.canvas).padding(HelStopDimens.Space20)) {
        Territories(cards = Cards, onGoToExplore = null)
    }
}

@Preview(name = "Loading")
@Preview(name = "Loading, large text", fontScale = 1.5f)
@Composable
private fun LoadingPreview() = HelStopTheme {
    Box(Modifier.background(HelStopTheme.colors.canvas).padding(HelStopDimens.Space20)) {
        LoadingShapes()
    }
}

@Preview(name = "Did not load", heightDp = 600)
@Composable
private fun ErrorPreview() = HelStopTheme {
    ProfileScreen(uiState = ProfileUiState.Error, onRetry = {}, onGoToExplore = {}) {}
}
