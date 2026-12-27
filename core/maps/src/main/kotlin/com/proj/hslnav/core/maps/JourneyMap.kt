package com.proj.hslnav.core.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpRect
import com.proj.hslnav.core.designsystem.HslNavTheme
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.DpPadding

/**
 * One **Journey** on the basemap, with the camera showing all of it. Moving the map keeps the
 * player's view until the screen is left.
 *
 * @param fitPadding space to keep free around the journey when it is first shown.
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
    var isFitted by rememberSaveable(trail.id) { mutableStateOf(false) }
    LaunchedEffect(mapState, bounds) {
        if (bounds != null && !isFitted) {
            mapState.fitCameraToBounds(bounds.toBoundingBox(), CameraFit(fitPadding = cameraPadding))
            isFitted = true
        }
    }

    MaplibreMap(
        modifier = modifier,
        state = mapState,
        uiOptions = remember(colors.canvas) { MapUiOptions { loadColor = colors.canvas } },
    )
}

private const val InitialJourneyZoom = 11.0
