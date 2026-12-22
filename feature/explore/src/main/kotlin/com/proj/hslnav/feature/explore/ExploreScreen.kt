package com.proj.hslnav.feature.explore

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.maps.TransitMap
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.launch

@Composable
internal fun ExploreRoute(
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestLocationPermission = rememberLocationPermissionRequest(
        locationState = uiState.locationState,
        onResult = viewModel::onRefreshLocation,
    )
    // Permission and location settings can change while the app is in the background.
    LifecycleResumeEffect(viewModel) {
        viewModel.onRefreshLocation()
        onPauseOrDispose {}
    }

    ExploreScreen(
        uiState = uiState,
        onSelectModeFilter = viewModel::onSelectModeFilter,
        onSelectStop = viewModel::onSelectStop,
        onRecenterMap = viewModel::onRecenterMap,
        onRetry = viewModel::onRetry,
        onAllowLocation = requestLocationPermission,
        onTurnOnLocation = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
        onStartJourney = onStartJourney,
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
    onTurnOnLocation: () -> Unit = {},
    mapContent: @Composable (ExploreUiState) -> Unit = { state ->
        TransitMap(
            items = state.mapItems,
            userPosition = state.userPosition,
            recenterRequest = state.recenterRequest,
            territories = state.territories,
            journeyTrails = state.journeyTrails,
            onItemClick = onSelectStop,
            modifier = Modifier.fillMaxSize(),
        )
    },
) {
    val colors = HslNavTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.PartiallyExpanded,
        skipHiddenState = false,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val sheetShape = RoundedCornerShape(
        topStart = HslNavDimens.RadiusSheet,
        topEnd = HslNavDimens.RadiusSheet,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .testTag(ExploreTestTags.Root),
    ) {
        val density = LocalDensity.current
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val peekHeightPx = with(density) { NearbySheetPeekHeight.toPx() }
        val maxSheetHeight = (maxHeight - 136.dp).coerceAtLeast(320.dp)
        val expandedHeightPx = with(density) { maxSheetHeight.toPx() }

        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = NearbySheetPeekHeight,
            sheetShape = sheetShape,
            sheetContainerColor = Color.Transparent,
            sheetContentColor = colors.inkPrimary,
            sheetTonalElevation = 0.dp,
            sheetShadowElevation = 0.dp,
            sheetDragHandle = null,
            containerColor = colors.canvas,
            sheetContent = {
                ExploreNearbySheetContent(
                    items = uiState.filteredItems,
                    discoveredLocationIds = uiState.discoveredLocationIds,
                    selectedStopId = uiState.selectedStopId,
                    progress = uiState.progress,
                    expanded = sheetState.targetValue == SheetValue.Expanded,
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
                )
            },
        ) {
            ExploreMapStage(
                uiState = uiState,
                sheetState = sheetState,
                containerHeightPx = containerHeightPx,
                peekHeightPx = peekHeightPx,
                expandedHeightPx = expandedHeightPx,
                onSelectModeFilter = onSelectModeFilter,
                onSelectStop = onSelectStop,
                onRecenterMap = onRecenterMap,
                onRetry = onRetry,
                onAllowLocation = onAllowLocation,
                onTurnOnLocation = onTurnOnLocation,
                onStartJourney = onStartJourney,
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
    onTurnOnLocation: () -> Unit,
    onStartJourney: () -> Unit,
    onRestoreSheet: () -> Unit,
    modifier: Modifier = Modifier,
    mapContent: @Composable (ExploreUiState) -> Unit,
) {
    val visibleSheetPx = sheetState.visibleHeightPx(containerHeightPx, peekHeightPx)
    val expansionSpan = (expandedHeightPx - peekHeightPx).coerceAtLeast(1f)
    val expansionFraction = ((visibleSheetPx - peekHeightPx) / expansionSpan).coerceIn(0f, 1f)

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(ExploreTestTags.MapContainer),
        ) {
            mapContent(uiState)
        }

        Column(
            modifier = Modifier.fillMaxSize()
                .padding(bottom = with(LocalDensity.current) { visibleSheetPx.coerceAtLeast(0f).toDp() }),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ExploreTopHud(
                uiState = uiState,
                onSelectModeFilter = onSelectModeFilter,
                onRetry = onRetry,
                onAllowLocation = onAllowLocation,
                onTurnOnLocation = onTurnOnLocation,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = HslNavDimens.Space12),
            )

            if (expansionFraction < 0.85f) {
                ExploreBottomActionBar(
                    progress = uiState.progress,
                    selectedItem = uiState.selectedItem,
                    isSelectedItemDiscovered = uiState.isSelectedItemDiscovered,
                    showRestoreSheetPill = sheetState.currentValue == SheetValue.Hidden,
                    nearbyCount = uiState.filteredItems.size,
                    onRestoreSheet = onRestoreSheet,
                    onDismissSelectedStop = { onSelectStop(null) },
                    onStartJourney = onStartJourney,
                    onRecenterMap = onRecenterMap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = (1f - expansionFraction * 1.4f).coerceIn(0f, 1f) },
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
