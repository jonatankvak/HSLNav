package com.helstop.feature.explore

import androidx.compose.foundation.background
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
import com.helstop.core.maps.TransitMap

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

/** @param mapContent gets the heights that the controls at the top and the **Explore Panel** cover. */
@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (ExploreUiState, PaddingValues) -> Unit = { state, coveredEdges ->
        TransitMap(
            items = state.stops.mapItems,
            userPosition = state.userPosition,
            recenterRequest = state.recenterRequest,
            coveredEdges = coveredEdges,
            territories = state.territories,
            activeJourneyTrail = state.activeJourneyTrail,
            selectedItemId = state.selectedStopId,
            onClick = { stopId -> onEvent(ExploreEvent.SelectStop(stopId)) },
            modifier = Modifier.fillMaxSize(),
        )
    },
) {
    val panelState = rememberExplorePanelState()
    LaunchedEffect(uiState.isOngoingJourneyActive) {
        if (uiState.isOngoingJourneyActive) panelState.collapseNow()
    }
    var hudHeightPx by remember { mutableIntStateOf(0) }
    val coveredEdges = with(LocalDensity.current) {
        PaddingValues(
            top = hudHeightPx.toDp(),
            bottom = if (uiState.isOngoingJourneyActive) 0.dp else panelState.collapsedHeightPx.toDp(),
        )
    }
    val horizontalCutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HelStopTheme.colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ExploreTestTags.MapContainer),
        ) {
            mapContent(uiState, coveredEdges)
        }
        ExploreStage(
            panelState = panelState,
            hud = {
                ExploreTopHud(
                    uiState = uiState,
                    onEvent = onEvent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { hudHeightPx = it.height }
                        .statusBarsPadding()
                        .windowInsetsPadding(horizontalCutoutInsets)
                        .padding(top = HelStopDimens.Space12),
                )
            },
            recenterButton = {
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
            },
            panel = {
                // During an Ongoing Journey, the Journey Strip of the app shell is right below the map instead.
                if (!uiState.isOngoingJourneyActive) {
                    ExplorePanel(uiState = uiState, state = panelState, onEvent = onEvent)
                }
            },
        )
    }
}

/**
 * Keeps the [panel] below the [hud], and the [recenterButton] just above it on the right. The button fades out while
 * the panel opens.
 */
@Composable
private fun ExploreStage(
    panelState: ExplorePanelState,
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
        // On a very low screen, the big button is more important than the filter chips.
        val panelPlaceable = panelSlot.firstOrNull()?.measure(
            loose.copy(maxHeight = belowHud.coerceAtLeast(minOf(height, MinPanelHeight.roundToPx()))),
        )
        val closedPanelHeight = if (panelPlaceable != null) panelState.collapsedHeightPx else 0
        val recenterPlaceable = recenterSlot.first().measure(
            loose.copy(maxHeight = (belowHud - closedPanelHeight).coerceAtLeast(0)),
        )
        val recenterAlpha = (1f - panelState.openFraction * 3f).coerceIn(0f, 1f)
        val panelY = height - (panelPlaceable?.height ?: 0)
        layout(constraints.maxWidth, height) {
            hudPlaceable.place(0, 0)
            if (recenterAlpha > 0f) {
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
