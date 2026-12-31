package com.proj.hslnav.core.maps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.HelsinkiCenter
import kotlinx.coroutines.flow.first
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.DisappearingCompassButton
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.DpPadding

/**
 * One **Journey** on the basemap, with the camera showing all of it. Once the player has moved the
 * map, their view is kept until the screen is left, also when the screen is rotated.
 *
 * The map is meant for the top of a screen: it keeps the journey clear of the status bar, but
 * something below it has to reach the navigation bar.
 *
 * @param hasTopStartButton whether the caller shows a map icon button over the top start corner,
 * which must not cover the journey.
 */
@Composable
fun JourneyMap(
    journey: JourneyMapData,
    hasTopStartButton: Boolean,
    modifier: Modifier = Modifier,
) {
    val safeArea = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(
        modifier = modifier
            // Otherwise the map credits would keep clear of a navigation bar that is not there.
            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        FittedJourneyMap(
            journey = journey,
            fitPadding = journeyFitPadding(DpSize(maxWidth, maxHeight), safeArea, direction, hasTopStartButton),
            // On the map itself, because that is what gets focus. It replaces MapLibre's own "Map".
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Map of the journey with ${journey.locationCountText}" },
        )
    }
}

/** Space to keep free around the journey on a map of [mapSize]. */
internal fun journeyFitPadding(
    mapSize: DpSize,
    safeArea: PaddingValues,
    direction: LayoutDirection,
    hasTopStartButton: Boolean,
): DpPadding {
    // A low map has no height to spare: there is more room beside the button than below it, and the
    // credits cover only the corners.
    val isLow = mapSize.width > mapSize.height * LOW_MAP_RATIO
    val besideButton = if (hasTopStartButton && isLow) MapButtonSpace else 0.dp
    val belowButton = if (hasTopStartButton && !isLow) MapButtonSpace else 0.dp
    val isLeftToRight = direction == LayoutDirection.Ltr
    return DpPadding(
        left = safeArea.calculateLeftPadding(direction) + JourneyMargin + if (isLeftToRight) besideButton else 0.dp,
        top = safeArea.calculateTopPadding() + JourneyMargin + belowButton,
        right = safeArea.calculateRightPadding(direction) + JourneyMargin + if (isLeftToRight) 0.dp else besideButton,
        bottom = JourneyMargin + if (isLow) 0.dp else MapCreditsSpace,
    )
}

@Composable
private fun FittedJourneyMap(
    journey: JourneyMapData,
    fitPadding: DpPadding,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val trailCollection = remember(journey) { listOf(journey.trail).toTrailFeatureCollection() }
    val locationBuckets = remember(journey) { journey.locations.partitionToFeatureCollections() }
    val bounds = remember(journey) { journey.bounds(MinSpanDegrees) }

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(OpenFreeMapLibertyStyleUri),
        initialCameraPosition = CameraPosition(
            center = (bounds?.center ?: HelsinkiCenter).toPosition(),
            zoom = InitialJourneyZoom,
        ),
    ) {
        JourneyTrailLayers(trailCollection, lineColor = colors.action, colors = colors)
        TransitLocationLayers(locationBuckets, colors)
    }

    var isMovedByPlayer by rememberSaveable(journey.trail.id) { mutableStateOf(false) }
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.cameraMoveReason }.first { it == CameraMoveReason.Gesture }
        isMovedByPlayer = true
    }
    // Only the size: the rest of the viewport changes with every move of the camera.
    val mapSize by remember(mapState) { derivedStateOf { mapState.viewport?.size } }
    LaunchedEffect(mapState, bounds, fitPadding, mapSize) {
        if (bounds != null && !isMovedByPlayer) {
            mapState.fitCameraToBounds(bounds.toBoundingBox(), CameraFit(fitPadding = fitPadding))
        }
    }

    MaplibreMap(
        modifier = modifier,
        state = mapState,
        uiOptions = remember(colors.canvas) { MapUiOptions { loadColor = colors.canvas } },
        overlay = {
            // No scale bar: the top start corner is for the caller.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .padding(MapOverlay.Spacing),
            ) {
                DisappearingCompassButton(modifier = Modifier.align(Alignment.TopEnd))
            }
            include(MapOverlay.AttributionOnly)
        },
    )
}

private const val InitialJourneyZoom = 11.0

/** About 900 m from south to north, so one stop is shown with the streets around it. */
private const val MinSpanDegrees = 0.008

/** In portrait the map is about square. */
private const val LOW_MAP_RATIO = 1.5f

private val JourneyMargin = HslNavDimens.Space24

/** What a map icon button takes up beyond the margin. */
private val MapButtonSpace = HslNavDimens.MinTouchTarget + HslNavDimens.TactileLip

/** The map credits along the bottom edge. */
private val MapCreditsSpace = 40.dp
