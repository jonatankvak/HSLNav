package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopFilterChip
import com.helstop.core.designsystem.HelStopMapOverlayPill
import com.helstop.core.designsystem.HelStopProgressBar
import com.helstop.core.designsystem.HelStopTabularText
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.SpaceGroteskFontFamily
import com.helstop.core.designsystem.compactLabel
import com.helstop.core.designsystem.isLargeText
import com.helstop.core.model.TransitMode

@Composable
internal fun ExploreTopHud(
    uiState: ExploreUiState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
    rewardOverrides: RewardHudOverrides? = null,
) {
    val shownLevel = rewardOverrides?.level ?: uiState.progression.level
    val shownTerritory = rewardOverrides?.territory ?: uiState.currentTerritory
    val showTerritoryProgress = rewardOverrides?.territory != null || !uiState.isCityPreview
    val isFindingPlayer = rewardOverrides?.territory == null && uiState.isFindingPlayer

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HelStopDimens.Space16),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LevelHudPill(
                level = shownLevel.level,
                totalXp = shownLevel.totalXp,
                levelProgressFraction = shownLevel.progressFraction,
                levelProgressProvider = rewardOverrides?.levelProgressProvider,
                highlightSweep = rewardOverrides?.xpHighlightSweep,
                onClick = { onEvent(ExploreEvent.OpenProfile) },
                modifier = Modifier.testTag(ExploreTestTags.LevelPill),
            )
            Spacer(modifier = Modifier.size(HelStopDimens.Space8))
            TerritorySummaryPill(
                territory = shownTerritory,
                showProgress = showTerritoryProgress,
                isFindingPlayer = isFindingPlayer,
                progressProvider = rewardOverrides?.territoryProgressProvider,
                modifier = Modifier.weight(1f, fill = false),
            )
        }

        if (!uiState.isOngoingJourneyActive && !uiState.isShowingRewards) {
            ModeFilterRow(
                modes = uiState.availableModeFilters,
                selectedMode = uiState.selectedModeFilter,
                onSelectMode = { mode -> onEvent(ExploreEvent.SelectModeFilter(mode)) },
            )
        }
    }
}

/**
 * **Level & XP pill** (`DESIGN.md` §7.1): Gold level circle with ink border, tabular `LV X · Y XP`
 * readout, and mini Gold progress bar. Large text has only `LV X` and the bar, so that the Territory Pill has room.
 */
@Composable
private fun LevelHudPill(
    level: Int,
    totalXp: Int,
    levelProgressFraction: Float,
    levelProgressProvider: (() -> Float)?,
    highlightSweep: (() -> Float?)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val isTextLarge = isLargeText()
    HelStopMapOverlayPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Level $level, $totalXp XP"
        },
        contentPadding = PaddingValues(
            start = if (isTextLarge) 12.dp else 6.dp,
            end = 12.dp,
            top = 6.dp,
            bottom = 6.dp,
        ),
        onClick = onClick,
    ) {
        if (!isTextLarge) {
            Box(
                modifier = Modifier
                    .size(HudPillContentHeight)
                    .clip(CircleShape)
                    .background(colors.reward)
                    .border(HelStopDimens.BorderStrong, colors.borderStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                HelStopTabularText(
                    text = "$level",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onReward,
                    maxLines = 1,
                    modifier = Modifier.hiddenFromTalkBack(),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HelStopTabularText(
                text = if (isTextLarge) "LV $level" else "LV $level · $totalXp XP",
                style = HudPillTextStyle,
                color = colors.inkPrimary,
                maxLines = 1,
                modifier = Modifier.hiddenFromTalkBack(),
            )
            HelStopProgressBar(
                progress = levelProgressFraction,
                height = HelStopDimens.MiniProgressTrackHeight,
                fillColor = colors.reward,
                progressProvider = levelProgressProvider,
                highlightSweep = highlightSweep,
                modifier = Modifier
                    .width(88.dp)
                    .clearAndSetSemantics {},
            )
        }
    }
}

/**
 * The name and the progress of the **Territory** around Explore. The bar fills up to the **Territory Claim**, and its
 * mark is the **Territory Milestone**.
 */
@Composable
private fun TerritorySummaryPill(
    territory: ExploreCurrentTerritory,
    showProgress: Boolean,
    isFindingPlayer: Boolean,
    modifier: Modifier = Modifier,
    progressProvider: (() -> Float)? = null,
) {
    val hasProgress = showProgress && !isFindingPlayer && territory.claimCount > 0
    HelStopMapOverlayPill(
        modifier = modifier.testTag(ExploreTestTags.TerritoryPill),
        contentPadding = PaddingValues(horizontal = if (hasProgress) 14.dp else 12.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = HudPillContentHeight),
            horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                hasProgress -> TerritoryPillProgress(territory = territory, progressProvider = progressProvider)

                isFindingPlayer -> {
                    ExploreSpinner(size = 14.dp)
                    TerritoryPillName("Finding you…")
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .size(HelStopDimens.LiveDotSize)
                            .clip(CircleShape)
                            .background(HelStopTheme.colors.action),
                    )
                    TerritoryPillName(territory.name)
                }
            }
        }
    }
}

@Composable
private fun TerritoryPillProgress(
    territory: ExploreCurrentTerritory,
    modifier: Modifier = Modifier,
    progressProvider: (() -> Float)? = null,
) {
    val progressText = "${territory.discoveredCount} of ${territory.claimCount} stops"
    Column(
        // The bar is as wide as the line above it.
        modifier = modifier
            .width(IntrinsicSize.Max)
            .semantics(mergeDescendants = true) {
                contentDescription = "${territory.name}, $progressText, Milestone at ${territory.milestoneCount}"
            },
        verticalArrangement = Arrangement.spacedBy(HelStopDimens.Space4),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8)) {
            TerritoryPillName(
                name = territory.name,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .hiddenFromTalkBack(),
            )
            HelStopTabularText(
                text = "${territory.discoveredCount} / ${territory.claimCount}",
                style = HudPillTextStyle,
                color = HelStopTheme.colors.inkMuted,
                maxLines = 1,
                modifier = Modifier.hiddenFromTalkBack(),
            )
        }
        HelStopProgressBar(
            progress = territory.discoveredCount.toFloat() / territory.claimCount,
            height = 7.dp,
            mark = territory.milestoneCount.toFloat() / territory.claimCount,
            progressProvider = progressProvider,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun TerritoryPillName(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        style = HudPillTextStyle,
        color = HelStopTheme.colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** For a text that the description of its pill already says. TalkBack would read both. */
private fun Modifier.hiddenFromTalkBack(): Modifier = semantics { hideFromAccessibility() }

/** The same in both pills, so that they line up. */
private val HudPillContentHeight = 30.dp

private val HudPillTextStyle: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.typography.labelSmall.copy(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

@Composable
private fun ModeFilterRow(
    modes: List<TransitMode>,
    selectedMode: TransitMode?,
    onSelectMode: (TransitMode?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = HelStopDimens.Space16)
            .selectableGroup()
            .testTag(ExploreTestTags.ModeFilterRow),
        horizontalArrangement = Arrangement.spacedBy(HelStopDimens.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HelStopFilterChip(
            label = "All",
            selected = selectedMode == null,
            onClick = { onSelectMode(null) },
            mode = null,
            modifier = Modifier.testTag(ExploreTestTags.modeChip(null)),
        )
        modes.forEach { mode ->
            HelStopFilterChip(
                label = mode.compactLabel,
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                mode = mode,
                modifier = Modifier.testTag(ExploreTestTags.modeChip(mode)),
            )
        }
    }
}
