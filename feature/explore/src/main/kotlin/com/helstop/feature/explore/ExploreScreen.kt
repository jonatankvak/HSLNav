package com.helstop.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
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
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onEvent: (ExploreEvent) -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (ExploreUiState) -> Unit = { state ->
        TransitMap(
            items = state.stops.mapItems,
            userPosition = state.userPosition,
            recenterRequest = state.recenterRequest,
            territories = state.territories,
            activeJourneyTrail = state.activeJourneyTrail,
            onItemClick = { stopId -> onEvent(ExploreEvent.SelectStop(stopId)) },
            modifier = Modifier.fillMaxSize(),
        )
    },
) {
    val colors = HelStopTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberStandardBottomSheetState(
        initialValue = if (uiState.isOngoingJourneyActive) SheetValue.Hidden else SheetValue.PartiallyExpanded,
        skipHiddenState = false,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val sheetShape = RoundedCornerShape(
        topStart = HelStopDimens.RadiusSheet,
        topEnd = HelStopDimens.RadiusSheet,
    )
    val density = LocalDensity.current
    val activePeekHeight = if (uiState.isOngoingJourneyActive) 0.dp else NearbySheetPeekHeight
    val peekHeightPx = with(density) { activePeekHeight.toPx() }
    val isSheetExpanded by remember(sheetState) {
        derivedStateOf { sheetState.targetValue == SheetValue.Expanded }
    }
    LaunchedEffect(uiState.isOngoingJourneyActive) {
        if (uiState.isOngoingJourneyActive) {
            sheetState.hide()
        } else if (sheetState.currentValue == SheetValue.Hidden) {
            sheetState.partialExpand()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
        val containerHeightPx = constraints.maxHeight.toFloat()
        val maxSheetHeight = (maxHeight - 136.dp).coerceAtLeast(320.dp)
        val expandedHeightPx = with(density) { maxSheetHeight.toPx() }
        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = activePeekHeight,
            sheetSwipeEnabled = !uiState.isOngoingJourneyActive,
            sheetShape = sheetShape,
            sheetContainerColor = Color.Transparent,
            sheetContentColor = colors.inkPrimary,
            sheetTonalElevation = 0.dp,
            sheetShadowElevation = 0.dp,
            sheetDragHandle = null,
            containerColor = colors.canvas,
            sheetContent = {
                if (!uiState.isOngoingJourneyActive) {
                    ExploreNearbySheetContent(
                        stops = uiState.stops.nearby,
                        selectedStopId = uiState.selectedStopId,
                        progression = uiState.progression,
                        expanded = isSheetExpanded,
                        maxSheetHeight = maxSheetHeight,
                        onToggleExpand = {
                            scope.launch { sheetState.toggleExpand() }
                        },
                        onSelectStop = { stopId ->
                            onEvent(ExploreEvent.SelectStop(stopId))
                            if (sheetState.currentValue == SheetValue.Expanded) {
                                scope.launch { sheetState.partialExpand() }
                            }
                        },
                        emptyContent = {
                            NearbyStatus(
                                nearbyTransitState = uiState.nearbyTransitState,
                                selectedMode = uiState.selectedModeFilter,
                                onRetry = { onEvent(ExploreEvent.Retry) },
                                onClearFilter = { onEvent(ExploreEvent.SelectModeFilter(null)) },
                            )
                        },
                    )
                }
            },
        ) {
            ExploreMapStage(
                uiState = uiState,
                sheetState = sheetState,
                containerHeightPx = containerHeightPx,
                peekHeightPx = peekHeightPx,
                expandedHeightPx = expandedHeightPx,
                onEvent = onEvent,
                onRestoreSheet = { scope.launch { sheetState.partialExpand() } },
                mapContent = mapContent,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExploreMapStage(
    uiState: ExploreUiState,
    sheetState: SheetState,
    containerHeightPx: Float,
    peekHeightPx: Float,
    expandedHeightPx: Float,
    onEvent: (ExploreEvent) -> Unit,
    onRestoreSheet: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (ExploreUiState) -> Unit,
) {
    val showBottomActionBar by remember(sheetState, containerHeightPx, peekHeightPx, expandedHeightPx) {
        derivedStateOf {
            sheetState.expansionFraction(containerHeightPx, peekHeightPx, expandedHeightPx) < 0.85f
        }
    }
    val isNearbySheetHidden by remember(sheetState) {
        derivedStateOf { sheetState.currentValue == SheetValue.Hidden }
    }
    val horizontalCutoutInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ExploreTestTags.MapContainer),
        ) {
            mapContent(uiState)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    // Defer sheet offset reads to the layout phase so dragging does not recompose Explore.
                    val stageHeightPx = constraints.maxHeight.toFloat()
                    val visibleSheetPx = if (uiState.isOngoingJourneyActive) {
                        0
                    } else {
                        sheetState.visibleHeightPx(stageHeightPx, peekHeightPx)
                            .roundToInt()
                            .coerceIn(0, constraints.maxHeight)
                    }
                    val availableHeight = (constraints.maxHeight - visibleSheetPx).coerceAtLeast(0)
                    val placeable = measurable.measure(
                        constraints.copy(
                            minHeight = availableHeight,
                            maxHeight = availableHeight,
                        ),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(0, 0)
                    }
                },
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ExploreTopHud(
                uiState = uiState,
                isNearbySheetHidden = isNearbySheetHidden,
                onEvent = onEvent,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(horizontalCutoutInsets)
                    .padding(top = HelStopDimens.Space12),
            )

            if (uiState.isOngoingJourneyActive) {
                // The Journey Strip of the app shell is right below.
                HelStopMapIconButton(
                    icon = HelStopIcons.Recenter,
                    contentDescription = "Recenter map",
                    onClick = { onEvent(ExploreEvent.RecenterMap) },
                    modifier = Modifier
                        .align(Alignment.End)
                        .windowInsetsPadding(horizontalCutoutInsets)
                        .padding(horizontal = HelStopDimens.Space16)
                        .padding(bottom = HelStopDimens.Space12)
                        .testTag(ExploreTestTags.RecenterButton),
                )
            } else if (showBottomActionBar) {
                ExploreBottomActionBar(
                    uiState = uiState,
                    showRestoreSheetPill = isNearbySheetHidden,
                    onRestoreSheet = onRestoreSheet,
                    onEvent = onEvent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(horizontalCutoutInsets)
                        .graphicsLayer {
                            val fraction = sheetState.expansionFraction(
                                containerHeightPx = containerHeightPx,
                                peekHeightPx = peekHeightPx,
                                expandedHeightPx = expandedHeightPx,
                            )
                            alpha = (1f - fraction * 1.4f).coerceIn(0f, 1f)
                        },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private suspend fun SheetState.toggleExpand() {
    if (currentValue == SheetValue.Expanded) {
        partialExpand()
    } else {
        expand()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.expansionFraction(
    containerHeightPx: Float,
    peekHeightPx: Float,
    expandedHeightPx: Float,
): Float {
    val visibleSheetPx = visibleHeightPx(containerHeightPx, peekHeightPx)
    val expansionSpan = (expandedHeightPx - peekHeightPx).coerceAtLeast(1f)
    return ((visibleSheetPx - peekHeightPx) / expansionSpan).coerceIn(0f, 1f)
}

@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.visibleHeightPx(
    containerHeightPx: Float,
    fallbackPeekHeightPx: Float,
): Float {
    val offset = runCatching { requireOffset() }.getOrNull()
    return when {
        offset != null && offset.isFinite() -> (containerHeightPx - offset).coerceIn(0f, containerHeightPx)
        currentValue == SheetValue.Hidden -> 0f
        else -> fallbackPeekHeightPx
    }
}
