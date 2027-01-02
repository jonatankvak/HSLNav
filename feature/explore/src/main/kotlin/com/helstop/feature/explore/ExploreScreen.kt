package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopMapIconButton
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.maps.RewardMapOverlay
import com.helstop.core.maps.TransitMap
import kotlin.math.roundToInt

@Composable
internal fun ExploreRoute(
    modifier: Modifier = Modifier,
    onOpenProfile: () -> Unit = {},
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val requestLocation = rememberExploreLocationAccess(
        locationState = uiState.locationState,
        onAccessChange = viewModel::onRefreshLocation,
        onReadyToStart = viewModel::onStartJourney,
        onRequirePreciseLocation = viewModel::onRequirePreciseLocation,
    )
    // Permission and location settings can change while the app is in the background.
    LifecycleResumeEffect(viewModel) {
        viewModel.onRefreshLocation()
        onPauseOrDispose {}
    }

    ExploreScreen(
        uiState = uiState,
        onEvent = { event ->
            when (event) {
                is ExploreEvent.Action -> viewModel.onAction(event)
                is ExploreEvent.LocationRequest -> requestLocation(event)
                ExploreEvent.OpenProfile -> onOpenProfile()
            }
        },
        modifier = modifier,
    )
}

/** @param mapContent optional custom map renderer; null uses [TransitMap] wired with rewards choreography. */
@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
    mapContent: (@Composable (ExploreUiState, PaddingValues) -> Unit)? = null,
) {
    val readyRewards = uiState.rewards as? ExploreRewardsUiState.Ready
    val choreography = readyRewards?.let { rememberRewardChoreography(it) }
    val panelState = rememberExplorePanelState()
    LaunchedEffect(uiState.isOngoingJourneyActive, uiState.isShowingRewards) {
        if (uiState.isOngoingJourneyActive || uiState.isShowingRewards) panelState.collapseNow()
    }
    var hudHeightPx by remember { mutableIntStateOf(0) }
    var rewardPanelHeightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiState.isShowingRewards) {
        if (!uiState.isShowingRewards) rewardPanelHeightPx = 0
    }
    val coveredEdges = with(LocalDensity.current) {
        PaddingValues(
            top = hudHeightPx.toDp(),
            bottom = when {
                uiState.isShowingRewards -> rewardPanelHeightPx.toDp()
                uiState.isOngoingJourneyActive -> 0.dp
                else -> panelState.collapsedHeightPx.toDp()
            },
        )
    }
    val horizontalCutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
    val mapTapToSkip = if (choreography != null && !choreography.isFinished) {
        Modifier.pointerInput(choreography.rewards.journeyId) {
            detectTapGestures { choreography.skip() }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HelStopTheme.colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(mapTapToSkip)
                .testTag(ExploreTestTags.MapContainer),
        ) {
            if (mapContent != null) {
                mapContent(uiState, coveredEdges)
            } else {
                DefaultExploreMap(
                    state = uiState,
                    coveredEdges = coveredEdges,
                    onEvent = onEvent,
                    choreography = choreography,
                )
            }
        }
        ExploreStage(
            panelState = panelState,
            isShowingRewards = uiState.isShowingRewards,
            hud = {
                ExploreTopHud(
                    uiState = uiState,
                    onEvent = onEvent,
                    rewardOverrides = choreography?.hudOverrides,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { hudHeightPx = it.height }
                        .statusBarsPadding()
                        .windowInsetsPadding(horizontalCutoutInsets)
                        .padding(top = HelStopDimens.Space12),
                )
            },
            recenterButton = {
                if (!uiState.isShowingRewards) {
                    HelStopMapIconButton(
                        icon = HelStopIcons.Recenter,
                        contentDescription = "Recenter map",
                        onClick = { onEvent(ExploreEvent.RecenterMap) },
                        modifier = Modifier
                            .windowInsetsPadding(horizontalCutoutInsets)
                            .padding(
                                start = HelStopDimens.Space16,
                                end = HelStopDimens.Space16,
                                bottom = HelStopDimens.Space12,
                            )
                            .testTag(ExploreTestTags.RecenterButton),
                    )
                }
            },
            panel = {
                ExploreBottomPanel(
                    uiState = uiState,
                    panelState = panelState,
                    choreography = choreography,
                    onEvent = onEvent,
                    onRewardPanelHeightChange = { rewardPanelHeightPx = it },
                )
            },
        )
    }
}

@Composable
private fun ExploreBottomPanel(
    uiState: ExploreUiState,
    panelState: ExplorePanelState,
    choreography: ExploreRewardChoreography?,
    onEvent: (ExploreEvent) -> Unit,
    onRewardPanelHeightChange: (Int) -> Unit,
) {
    val rewards = uiState.rewards
    when {
        rewards != null -> ExploreRewardPanel(
            rewards = rewards,
            choreography = choreography,
            onDone = { onEvent(ExploreEvent.DismissRewards) },
            onRetry = { onEvent(ExploreEvent.RetryRewards) },
            modifier = Modifier.onSizeChanged { onRewardPanelHeightChange(it.height) },
        )
        // During an Ongoing Journey, the Journey Strip of the app shell is right below the map instead.
        !uiState.isOngoingJourneyActive -> ExplorePanel(
            uiState = uiState,
            state = panelState,
            onEvent = onEvent,
        )
    }
}

@Composable
private fun DefaultExploreMap(
    state: ExploreUiState,
    coveredEdges: PaddingValues,
    onEvent: (ExploreEvent) -> Unit,
    choreography: ExploreRewardChoreography? = null,
) {
    val rewards = state.rewards
    val revealNewStops = choreography?.revealStops == true
    val isAnimationFinished = choreography?.isFinished == true
    val rewardOverlay = remember(rewards, choreography, revealNewStops, isAnimationFinished) {
        when {
            rewards is ExploreRewardsUiState.Ready && choreography != null -> RewardMapOverlay(
                journeyId = rewards.journeyId,
                trail = rewards.mapData.trail,
                knownStops = rewards.knownMapStops,
                newStops = rewards.newMapStops,
                pathProgress = choreography.pathProgressProvider,
                revealNewStops = revealNewStops,
                isAnimationFinished = isAnimationFinished,
            )

            rewards is ExploreRewardsUiState.Loading -> RewardMapOverlay(
                journeyId = rewards.journeyId,
                trail = rewards.path,
                knownStops = rewards.passedStops,
                newStops = emptyList(),
                revealNewStops = false,
                isAnimationFinished = true,
            )

            rewards is ExploreRewardsUiState.Error -> RewardMapOverlay(
                journeyId = rewards.journeyId,
                trail = rewards.path,
                knownStops = rewards.passedStops,
                newStops = emptyList(),
                revealNewStops = false,
                isAnimationFinished = true,
            )

            else -> null
        }
    }
    val territories = when {
        rewards is ExploreRewardsUiState.Ready && choreography != null ->
            if (choreography.showTerritories) rewards.highlightedTerritories else rewards.preJourneyTerritories
        else -> state.territories
    }

    TransitMap(
        items = state.stops.mapItems,
        userPosition = state.userPosition,
        recenterRequest = state.recenterRequest,
        coveredEdges = coveredEdges,
        territories = territories,
        activeJourneyTrail = state.activeJourneyTrail,
        selectedItemId = state.selectedStopId,
        rewardOverlay = rewardOverlay,
        onClick = { stopId ->
            if (choreography != null && !choreography.isFinished) {
                choreography.skip()
            } else if (!state.isShowingRewards) {
                onEvent(ExploreEvent.SelectStop(stopId))
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * Keeps the [panel] below the [hud], and the [recenterButton] just above it on the right. The button fades out while
 * the panel opens, and is hidden while showing rewards.
 */
@Composable
private fun ExploreStage(
    panelState: ExplorePanelState,
    isShowingRewards: Boolean,
    hud: @Composable () -> Unit,
    recenterButton: @Composable () -> Unit,
    panel: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(hud, recenterButton, panel),
        modifier = modifier.fillMaxSize(),
    ) { (hudSlot, recenterSlot, panelSlot), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val height = constraints.maxHeight
        val hudPlaceable = hudSlot.first().measure(loose)
        val belowHud = height - hudPlaceable.height - HelStopDimens.Space8.roundToPx()
        val panelMaxHeight = if (isShowingRewards) {
            minOf(belowHud, (height * MaxRewardPanelHeightFraction).roundToInt())
                .coerceAtLeast(minOf(height, MinRewardPanelHeight.roundToPx()))
        } else {
            // On a very low screen, the big button is more important than the filter chips.
            belowHud.coerceAtLeast(minOf(height, MinPanelHeight.roundToPx()))
        }
        val panelPlaceable = panelSlot.firstOrNull()?.measure(loose.copy(maxHeight = panelMaxHeight))
        val closedPanelHeight = if (panelPlaceable != null && !isShowingRewards) panelState.collapsedHeightPx else 0
        val recenterPlaceable = recenterSlot.firstOrNull()?.measure(
            loose.copy(maxHeight = (belowHud - closedPanelHeight).coerceAtLeast(0)),
        )
        val recenterAlpha = if (isShowingRewards) 0f else (1f - panelState.openFraction * 3f).coerceIn(0f, 1f)
        val panelY = height - (panelPlaceable?.height ?: 0)
        layout(constraints.maxWidth, height) {
            hudPlaceable.place(0, 0)
            if (recenterPlaceable != null && recenterAlpha > 0f) {
                recenterPlaceable.placeWithLayer(
                    x = constraints.maxWidth - recenterPlaceable.width,
                    y = panelY - recenterPlaceable.height,
                ) { alpha = recenterAlpha }
            }
            panelPlaceable?.place(0, panelY)
        }
    }
}

private val MinPanelHeight = 320.dp
private val MinRewardPanelHeight = 180.dp
private const val MaxRewardPanelHeightFraction = 0.60f
