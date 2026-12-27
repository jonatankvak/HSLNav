package com.proj.hslnav.core.maps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.ui.unit.DpRect
import com.proj.hslnav.core.designsystem.HslNavTheme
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
 * @param fitPadding space to keep free around the journey.
 */
@Composable
fun JourneyMap(
    trail: JourneyTrail,
    stops: List<TransitMapItem>,
    fitPadding: DpRect,
    modifier: Modifier = Modifier,
    styleUri: String = OpenFreeMapLibertyStyleUri,
) {
    val colors = HslNavTheme.colors
    val trailCollection = remember(trail) { listOf(trail).toTrailFeatureCollection() }
    val stopBuckets = remember(stops) { stops.partitionToFeatureCollections() }
    val bounds = remember(trail, stops) { (trail.points + stops.map(TransitMapItem::position)).toBounds() }

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(styleUri),
        initialCameraPosition = CameraPosition(
            center = (bounds?.center ?: HelsinkiCenter).toPosition(),
            zoom = InitialJourneyZoom,
        ),
    ) {
        JourneyTrailLayers(trailCollection, lineColor = colors.action, colors = colors)
        TransitLocationLayers(stopBuckets, colors)
    }

    val cameraPadding = with(fitPadding) { DpPadding(left = left, top = top, right = right, bottom = bottom) }
    var isMovedByPlayer by rememberSaveable(trail.id) { mutableStateOf(false) }
    LaunchedEffect(mapState) {
        snapshotFlow { mapState.cameraMoveReason }.first { it == CameraMoveReason.Gesture }
        isMovedByPlayer = true
    }
    // Only the size: the rest of the viewport changes with every move of the camera.
    val mapSize by remember(mapState) { derivedStateOf { mapState.viewport?.size } }
    LaunchedEffect(mapState, bounds, cameraPadding, mapSize) {
        if (bounds != null && !isMovedByPlayer) {
            mapState.fitCameraToBounds(bounds.toBoundingBox(), CameraFit(fitPadding = cameraPadding))
        }
    }

    MaplibreMap(
        modifier = modifier,
        state = mapState,
        uiOptions = remember(colors.canvas) { MapUiOptions { loadColor = colors.canvas } },
        overlay = {
            // No scale bar: it would be hidden behind the button to leave the screen.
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
