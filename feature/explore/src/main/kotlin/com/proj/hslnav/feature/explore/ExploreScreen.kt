package com.proj.hslnav.feature.explore

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.data.ongoing.explanationText
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.maps.TransitMap
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun ExploreRoute(
    onOpenReveal: (journeyId: String, droppedRideNotes: List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenProfile: () -> Unit = {},
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentOnOpenReveal by rememberUpdatedState(onOpenReveal)
    val requestLocationPermission = rememberLocationPermissionRequest(
        locationState = uiState.locationState,
        onResult = viewModel::onRefreshLocation,
    )
    val requestStartJourney = rememberStartJourneyPermissionRequest(
        hasPrecisePermission = viewModel::hasPreciseLocationPermission,
        onRefreshLocation = viewModel::onRefreshLocation,
        onReadyToStart = { viewModel.onOngoingJourneyAction(OngoingJourneyAction.Start) },
        onRequirePreciseLocation = { viewModel.onOngoingJourneyAction(OngoingJourneyAction.RequirePreciseLocation) },
    )
    val requestInJourneyPreciseLocation = rememberPreciseLocationUpgradeRequest(
        hasPrecisePermission = viewModel::hasPreciseLocationPermission,
        onRefreshLocation = viewModel::onRefreshLocation,
    )
    // Permission and location settings can change while the app is in the background.
    LifecycleResumeEffect(viewModel) {
        viewModel.onRefreshLocation()
        onPauseOrDispose {}
    }

    val endedJourney = uiState.ongoingJourney?.takeIf {
        it.phase == OngoingJourneyPhase.ENDED && it.acceptedJourneyId != null
    }
    LaunchedEffect(endedJourney?.id, endedJourney?.acceptedJourneyId) {
        val journeyId = endedJourney?.acceptedJourneyId ?: return@LaunchedEffect
        val droppedNotes = endedJourney.rejected.map { it.explanationText() }.distinct()
        currentOnOpenReveal(journeyId, droppedNotes)
        viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissEnded)
    }

    ExploreScreen(
        uiState = uiState,
        onSelectModeFilter = viewModel::onSelectModeFilter,
        onSelectStop = viewModel::onSelectStop,
        onRecenterMap = viewModel::onRecenterMap,
        onRetry = viewModel::onRetry,
        onAllowLocation = requestLocationPermission,
        onAllowPreciseLocation = requestStartJourney,
        onAllowOngoingPreciseLocation = requestInJourneyPreciseLocation,
        onTurnOnLocation = {
            try {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // Minimal Android environments may omit the location settings activity.
            }
        },
        onStartJourney = requestStartJourney,
        onFinishJourney = { viewModel.onOngoingJourneyAction(OngoingJourneyAction.Finish) },
        onAnswerVehicleQuestion = { question, vehicleId ->
            viewModel.onOngoingJourneyAction(OngoingJourneyAction.Answer(question, vehicleId))
        },
        onDismissEndedJourney = { viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissEnded) },
        onDismissStartNotice = { viewModel.onOngoingJourneyAction(OngoingJourneyAction.DismissStartNotice) },
        onMarkProblem = viewModel::onMarkProblem,
        onOpenProfile = onOpenProfile,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onSelectModeFilter: (TransitMode?) -> Unit,
    onSelectStop: (String?) -> Unit,
    onRecenterMap: () -> Unit,
    onRetry: () -> Unit,
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
    onAllowLocation: () -> Unit = {},
    onAllowPreciseLocation: () -> Unit = onAllowLocation,
    onAllowOngoingPreciseLocation: () -> Unit = onAllowPreciseLocation,
    onTurnOnLocation: () -> Unit = {},
    onFinishJourney: () -> Unit = {},
    onAnswerVehicleQuestion: (VehicleQuestion, LiveVehicleId?) -> Unit = { _, _ -> },
    onDismissEndedJourney: () -> Unit = {},
    onDismissStartNotice: () -> Unit = {},
    onMarkProblem: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    mapContent: @Composable (ExploreUiState) -> Unit = { state ->
        TransitMap(
            items = state.mapItems,
            userPosition = state.userPosition,
            recenterRequest = state.recenterRequest,
            territories = state.territories,
            journeyTrails = state.journeyTrails,
            activeJourneyTrail = state.activeJourneyTrail,
            onItemClick = onSelectStop,
            modifier = Modifier.fillMaxSize(),
        )
    },
) {
    val colors = HslNavTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberStandardBottomSheetState(
        initialValue = if (uiState.isOngoingJourneyActive) SheetValue.Hidden else SheetValue.PartiallyExpanded,
        skipHiddenState = false,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val sheetShape = RoundedCornerShape(
        topStart = HslNavDimens.RadiusSheet,
        topEnd = HslNavDimens.RadiusSheet,
    )
    val density = LocalDensity.current
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    var containerHeightPx by remember(windowHeightPx) { mutableIntStateOf(windowHeightPx) }
    val activePeekHeight = if (uiState.isOngoingJourneyActive) 0.dp else NearbySheetPeekHeight
    val peekHeightPx = with(density) { activePeekHeight.toPx() }
    val maxSheetHeight = remember(containerHeightPx, density) {
        with(density) { (containerHeightPx.toDp() - 136.dp).coerceAtLeast(320.dp) }
    }
    val expandedHeightPx = with(density) { maxSheetHeight.toPx() }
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.height > 0 && size.height != containerHeightPx) {
                    containerHeightPx = size.height
                }
            }
            .background(colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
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
                        items = uiState.filteredItems,
                        discoveredLocationIds = uiState.discoveredLocationIds,
                        selectedStopId = uiState.selectedStopId,
                        progress = uiState.progress,
                        expanded = isSheetExpanded,
                        maxSheetHeight = maxSheetHeight,
                        onToggleExpand = {
                            scope.launch { sheetState.toggleExpand() }
                        },
                        onSelectStop = { stopId ->
                            onSelectStop(stopId)
                            if (sheetState.currentValue == SheetValue.Expanded) {
                                scope.launch { sheetState.partialExpand() }
                            }
                        },
                        emptyContent = {
                            NearbyStatus(
                                nearbyTransitState = uiState.nearbyTransitState,
                                selectedMode = uiState.selectedModeFilter,
                                onRetry = onRetry,
                                onClearFilter = { onSelectModeFilter(null) },
                            )
                        },
                    )
                }
            },
        ) {
            ExploreMapStage(
                uiState = uiState,
                sheetState = sheetState,
                containerHeightPx = containerHeightPx.toFloat(),
                peekHeightPx = peekHeightPx,
                expandedHeightPx = expandedHeightPx,
                onSelectModeFilter = onSelectModeFilter,
                onSelectStop = onSelectStop,
                onRecenterMap = onRecenterMap,
                onRetry = onRetry,
                onAllowLocation = onAllowLocation,
                onAllowPreciseLocation = onAllowPreciseLocation,
                onAllowOngoingPreciseLocation = onAllowOngoingPreciseLocation,
                onTurnOnLocation = onTurnOnLocation,
                onStartJourney = onStartJourney,
                onFinishJourney = onFinishJourney,
                onAnswerVehicleQuestion = onAnswerVehicleQuestion,
                onDismissEndedJourney = onDismissEndedJourney,
                onDismissStartNotice = onDismissStartNotice,
                onMarkProblem = onMarkProblem,
                onOpenProfile = onOpenProfile,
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
    onSelectModeFilter: (TransitMode?) -> Unit,
    onSelectStop: (String?) -> Unit,
    onRecenterMap: () -> Unit,
    onRetry: () -> Unit,
    onAllowLocation: () -> Unit,
    onAllowPreciseLocation: () -> Unit,
    onAllowOngoingPreciseLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    onStartJourney: () -> Unit,
    onFinishJourney: () -> Unit,
    onAnswerVehicleQuestion: (VehicleQuestion, LiveVehicleId?) -> Unit,
    onDismissEndedJourney: () -> Unit,
    onDismissStartNotice: () -> Unit,
    onMarkProblem: () -> Unit,
    onOpenProfile: () -> Unit,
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
                onSelectModeFilter = onSelectModeFilter,
                onRetry = onRetry,
                onAllowLocation = onAllowLocation,
                onTurnOnLocation = onTurnOnLocation,
                onOpenProfile = onOpenProfile,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(horizontalCutoutInsets)
                    .padding(top = HslNavDimens.Space12),
            )

            val ongoing = uiState.ongoingJourney
            if (ongoing != null) {
                ExploreOngoingJourneyOverlay(
                    journey = ongoing,
                    onRecenterMap = onRecenterMap,
                    onFinishJourney = onFinishJourney,
                    onAnswerQuestion = onAnswerVehicleQuestion,
                    onDismissEndedJourney = onDismissEndedJourney,
                    onAllowPreciseLocation = onAllowOngoingPreciseLocation,
                    onTurnOnLocation = onTurnOnLocation,
                    isFieldRecordingActive = uiState.isFieldRecordingActive,
                    lastProblemMarkEpochMillis = uiState.lastProblemMarkEpochMillis,
                    onMarkProblem = onMarkProblem,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .windowInsetsPadding(horizontalCutoutInsets),
                )
            } else if (showBottomActionBar) {
                ExploreBottomActionBar(
                    progress = uiState.progress,
                    selectedItem = uiState.selectedItem,
                    isSelectedItemDiscovered = uiState.isSelectedItemDiscovered,
                    showRestoreSheetPill = isNearbySheetHidden,
                    nearbyCount = uiState.filteredItems.size,
                    onRestoreSheet = onRestoreSheet,
                    onDismissSelectedStop = { onSelectStop(null) },
                    onStartJourney = onStartJourney,
                    onRecenterMap = onRecenterMap,
                    preciseLocationNeededForStart = uiState.preciseLocationNeededForStart,
                    startJourneyError = uiState.startJourneyError,
                    isFieldRecordingActive = uiState.isFieldRecordingActive,
                    lastProblemMarkEpochMillis = uiState.lastProblemMarkEpochMillis,
                    onAllowPreciseLocation = onAllowPreciseLocation,
                    onDismissStartNotice = onDismissStartNotice,
                    onMarkProblem = onMarkProblem,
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
