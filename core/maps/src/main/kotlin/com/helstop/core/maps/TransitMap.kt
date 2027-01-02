package com.helstop.core.maps

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.helstop.core.designsystem.HelStopColors
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.HelsinkiCenter
import com.helstop.core.model.TransitMode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.JsonObject
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.CubicBezier
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.case
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.value.ColorValue
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.DisappearingCompassButton
import org.maplibre.compose.overlay.ExpandingAttributionButton
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point

internal const val OpenFreeMapLibertyStyleUri = "https://tiles.openfreemap.org/styles/liberty"
private const val DefaultMapZoom = 13.2

/**
 * @param coveredEdges what something else covers. The map's own controls stay clear of it. The camera centers above the
 * bottom edge, and ignores the others, because on a low screen nothing might be left between them.
 * @param selectedItemId the item of [items] whose pin grows. The camera moves to it once, when it becomes selected.
 * @param rewardOverlay when non-null, shows the revealed **Journey** on the map (`DESIGN.md` §7.3) in place of nearby
 * stops and the user puck, fitting the whole path between the HUD and the bottom panel.
 * @param onClick gets the id of the item, or null for a tap on the empty map (or anywhere on the map during Rewards).
 */
@Composable
fun TransitMap(
    items: List<TransitMapItem>,
    userPosition: GeoPoint?,
    recenterRequest: Int,
    modifier: Modifier = Modifier,
    coveredEdges: PaddingValues = PaddingValues(),
    territories: List<TerritoryOverlay> = emptyList(),
    activeJourneyTrail: JourneyTrail? = null,
    selectedItemId: String? = null,
    rewardOverlay: RewardMapOverlay? = null,
    onClick: ((itemId: String?) -> Unit)? = null,
) {
    val colors = HelStopTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val initialCenter = remember { userPosition ?: HelsinkiCenter }
    val isShowingRewards = rewardOverlay != null
    val visibleItems = remember(items, isShowingRewards) { if (isShowingRewards) emptyList() else items }
    val itemBuckets = remember(visibleItems) { visibleItems.partitionToFeatureCollections() }
    val territoryBuckets = remember(territories) { territories.partitionToFeatureCollections() }
    val measuredRewardTrail = remember(rewardOverlay?.trail) {
        rewardOverlay?.trail?.let(::MeasuredJourneyTrail)
    }
    val activeTrailCollection = remember(activeJourneyTrail, isShowingRewards) {
        if (isShowingRewards) {
            FeatureCollection(
                emptyList(),
            )
        } else {
            listOfNotNull(activeJourneyTrail).toTrailFeatureCollection()
        }
    }
    val rewardKnownStops = remember(rewardOverlay?.knownStops) {
        rewardOverlay?.knownStops.orEmpty().toLocationFeatureCollection()
    }
    val userCollection = remember(userPosition, isShowingRewards) {
        (if (isShowingRewards) null else userPosition).toUserFeatureCollection()
    }
    val selectedItem = remember(visibleItems, selectedItemId) {
        visibleItems.firstOrNull { it.id == selectedItemId }
    }
    val selectedBuckets = remember(selectedItem) {
        // The glint stays as it is below the larger pin.
        listOfNotNull(selectedItem).partitionToFeatureCollections()
            .copy(undiscoveredNearbyGlint = FeatureCollection(emptyList()))
    }
    val selectedPinScale = animateSelectedPinScale(selectedItem?.id, reducedMotion)

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(OpenFreeMapLibertyStyleUri),
        initialCameraPosition = CameraPosition(
            center = initialCenter.toPosition(),
            zoom = DefaultMapZoom,
        ),
    ) {
        TerritoryLayers(territoryBuckets, colors)
        val trailCollection = if (measuredRewardTrail != null && rewardOverlay != null) {
            measuredRewardTrail.toFeatureCollection(rewardOverlay.pathProgress())
        } else {
            activeTrailCollection
        }
        JourneyTrailLayers(trailCollection, lineColor = const(colors.live), colors = colors)
        RewardKnownStopLayers(rewardKnownStops, colors)
        TransitLocationLayers(itemBuckets, colors)
        // Drawn over the normal pin, which still gets the taps.
        TransitLocationLayers(selectedBuckets, colors, scale = selectedPinScale.value, idPrefix = "selected-")
        UserLocationPuckLayers(userCollection, colors)
    }

    TransitMapCameraEffects(
        mapState = mapState,
        userPosition = userPosition,
        recenterRequest = recenterRequest,
        selectedItem = selectedItem,
        rewardOverlay = rewardOverlay,
        coveredEdges = coveredEdges,
        reducedMotion = reducedMotion,
    )

    val interactions = rememberTransitMapInteractions(
        mapState = mapState,
        isShowingRewards = rewardOverlay != null,
        onClick = onClick,
    )

    val uiOptions = remember(colors.canvas) {
        MapUiOptions {
            loadColor = colors.canvas
        }
    }

    MaplibreMap(
        modifier = modifier,
        state = mapState,
        interactions = interactions,
        uiOptions = uiOptions,
        viewportInsets = PaddingValues(bottom = coveredEdges.calculateBottomPadding()),
        overlay = {
            if (rewardOverlay != null) {
                RewardNewStopOverlays(overlay = rewardOverlay, colors = colors)
            }
            MapOwnControls(coveredEdges)
        },
    )
}

@Composable
private fun TransitMapCameraEffects(
    mapState: MapState,
    userPosition: GeoPoint?,
    recenterRequest: Int,
    selectedItem: TransitMapItem?,
    rewardOverlay: RewardMapOverlay?,
    coveredEdges: PaddingValues,
    reducedMotion: Boolean,
) {
    val cameraAnimation = remember(reducedMotion) {
        if (reducedMotion) {
            CameraAnimation.Ease { duration = Duration.ZERO }
        } else {
            CameraAnimation.Ease.Standard
        }
    }

    // Move to the player when they are located, and back to central Helsinki when location is lost, because
    // the stops shown then are the ones there. A weak signal keeps the last fix, so it never moves the camera.
    val isLocated = userPosition != null
    var wasLocated by rememberSaveable { mutableStateOf(isLocated) }
    LaunchedEffect(isLocated, rewardOverlay != null) {
        // Rotating or returning to the map keeps the restored camera.
        if (isLocated == wasLocated || rewardOverlay != null) return@LaunchedEffect
        wasLocated = isLocated
        mapState.animateCamera(
            update = CameraUpdate(
                center = (userPosition ?: HelsinkiCenter).toPosition(),
                zoom = DefaultMapZoom,
            ),
            animation = cameraAnimation,
        )
    }
    val initialRecenterRequest = remember { recenterRequest }
    LaunchedEffect(recenterRequest) {
        if (recenterRequest != initialRecenterRequest && rewardOverlay == null) {
            val target = userPosition ?: HelsinkiCenter
            mapState.animateCamera(
                update = CameraUpdate(
                    center = target.toPosition(),
                    zoom = DefaultMapZoom,
                ),
                animation = cameraAnimation,
            )
        }
    }

    if (rewardOverlay != null) {
        FitRewardBounds(mapState = mapState, overlay = rewardOverlay, coveredEdges = coveredEdges)
    }

    FlyToSelectedItem(mapState, selectedItem, reducedMotion)
}

/** Null when the camera stays: nothing is selected, or the camera has already moved to this item. */
internal fun cameraTargetForSelection(lastSelectedId: String?, selectedItem: TransitMapItem?): GeoPoint? =
    selectedItem?.takeIf { it.id != lastSelectedId }?.position

/** Grows with a small bounce each time another item is selected. */
@Composable
private fun animateSelectedPinScale(selectedItemId: String?, reducedMotion: Boolean): State<Float> {
    val scale = remember(selectedItemId) { Animatable(1f) }
    LaunchedEffect(scale, reducedMotion) {
        if (reducedMotion) {
            scale.snapTo(SELECTED_PIN_SCALE)
        } else {
            scale.animateTo(SELECTED_PIN_SCALE, spring(dampingRatio = 0.5f, stiffness = 500f))
        }
    }
    return scale.asState()
}

@Composable
private fun FlyToSelectedItem(mapState: MapState, selectedItem: TransitMapItem?, reducedMotion: Boolean) {
    // Rotating or returning to the map keeps the restored camera.
    var lastSelectedId by rememberSaveable { mutableStateOf(selectedItem?.id) }
    LaunchedEffect(mapState, selectedItem?.id) {
        val target = cameraTargetForSelection(lastSelectedId, selectedItem)
        lastSelectedId = selectedItem?.id
        if (target != null) {
            mapState.animateCamera(
                update = CameraUpdate(center = target.toPosition()),
                animation = CameraAnimation.Ease {
                    duration = if (reducedMotion) Duration.ZERO else SelectedItemFlight
                    easing = EaseOut
                },
            )
        }
    }
}

/**
 * A compass while the map is rotated, and the attribution that the map data license requires. The attribution is on the
 * left, because the app has its own button on the right.
 */
@Composable
private fun MapOverlayScope.MapOwnControls(coveredEdges: PaddingValues) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(coveredEdges)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(MapOverlay.Spacing),
    ) {
        DisappearingCompassButton(modifier = Modifier.align(Alignment.TopEnd))
        ExpandingAttributionButton(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(end = MapButtonSpace),
            contentAlignment = Alignment.BottomStart,
        )
    }
}

@Composable
private fun TerritoryLayers(
    buckets: TerritoryOverlayBuckets,
    colors: HelStopColors,
) {
    val unclaimedSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.unclaimed))
    val inProgressSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.inProgress))
    val claimedSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.claimed))
    val highlightedSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.highlighted))

    // Unclaimed territory: subtle 10% slate mist veil + dashed muted boundary
    FillLayer(
        id = TerritoriesUnclaimedFillLayer,
        source = unclaimedSource,
        color = const(colors.borderStrong),
        opacity = const(0.10f),
    )
    LineLayer(
        id = TerritoriesUnclaimedBorderLayer,
        source = unclaimedSource,
        color = const(colors.inkMuted),
        width = const(1.5.dp),
        dasharray = const(listOf(4f, 3f)),
    )

    // In-progress territory: soft 12% Reward Gold tint + 1.5dp gold boundary
    FillLayer(
        id = TerritoriesInProgressFillLayer,
        source = inProgressSource,
        color = const(colors.reward),
        opacity = const(0.12f),
    )
    LineLayer(
        id = TerritoriesInProgressBorderLayer,
        source = inProgressSource,
        color = const(colors.reward),
        opacity = const(0.85f),
        width = const(1.5.dp),
    )

    // Claimed territory: crisp clear map with subtle 8% accent edge + 2dp Tram Green boundary
    FillLayer(
        id = TerritoriesClaimedFillLayer,
        source = claimedSource,
        color = const(colors.action),
        opacity = const(0.08f),
    )
    LineLayer(
        id = TerritoriesClaimedBorderLayer,
        source = claimedSource,
        color = const(colors.action),
        opacity = const(0.90f),
        width = const(2.dp),
    )

    // Lit-up territory during Rewards: bold 30% Reward Gold fill + 2.5dp gold lip border
    FillLayer(
        id = TerritoriesHighlightedFillLayer,
        source = highlightedSource,
        color = const(colors.reward),
        opacity = const(0.30f),
    )
    LineLayer(
        id = TerritoriesHighlightedBorderLayer,
        source = highlightedSource,
        color = const(colors.rewardLip),
        width = const(2.5.dp),
    )
}

@Composable
internal fun JourneyTrailLayers(
    trail: FeatureCollection<LineString, JsonObject>,
    lineColor: Expression<ColorValue>,
    colors: HelStopColors,
) {
    val trailSource = rememberGeoJsonSource(data = GeoJsonData.Features(trail))

    LineLayer(
        id = JourneyTrailInkCasingLayer,
        source = trailSource,
        color = const(colors.borderStrong),
        width = const(TrailStyle.InkCasingWidth),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = JourneyTrailCasingLayer,
        source = trailSource,
        color = const(colors.surface),
        width = const(TrailStyle.CasingWidth),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = JourneyTrailLayer,
        source = trailSource,
        color = lineColor,
        width = const(TrailStyle.CoreWidth),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
}

@Composable
internal fun TransitLocationLayers(
    buckets: TransitMapItemBuckets,
    colors: HelStopColors,
    scale: Float = 1f,
    idPrefix: String = "",
) {
    val undiscoveredGlintSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.undiscoveredNearbyGlint))
    val undiscoveredSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.undiscovered))
    val discoveredStopsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStops))
    val discoveredStationsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStations))

    val primaryModeColor = remember(colors) { colors.primaryModeColorExpression(unknown = colors.action) }
    val newlyDiscoveredFilter = remember { feature[PropertyNewlyDiscovered].asBoolean(const(false)) }

    // Subtle Reward Gold glint beacon behind up to 4 nearby undiscovered targets
    CircleLayer(
        id = idPrefix + UndiscoveredGlintLayer,
        source = undiscoveredGlintSource,
        radius = const(11.dp * scale),
        color = const(colors.reward),
        opacity = const(0.24f),
        strokeColor = const(colors.reward),
        strokeWidth = const(1.5.dp * scale),
    )

    // Hollow undiscovered stops: white fill + 2dp undiscoveredPin stroke
    CircleLayer(
        id = idPrefix + UndiscoveredLayer,
        source = undiscoveredSource,
        radius = const(4.5.dp * scale),
        color = const(colors.surface),
        strokeColor = const(colors.undiscoveredPin),
        strokeWidth = const(2.dp * scale),
    )

    // Gold celebration ripple halos for newly discovered stops/stations
    CircleLayer(
        id = idPrefix + NewlyDiscoveredStopsHaloLayer,
        source = discoveredStopsSource,
        filter = newlyDiscoveredFilter,
        radius = const(DiscoveredMarkerStyle.Stop.haloRadius * scale),
        color = const(colors.reward),
        opacity = const(DiscoveredMarkerStyle.HALO_OPACITY),
    )
    CircleLayer(
        id = idPrefix + NewlyDiscoveredStationsHaloLayer,
        source = discoveredStationsSource,
        filter = newlyDiscoveredFilter,
        radius = const(DiscoveredMarkerStyle.Station.haloRadius * scale),
        color = const(colors.reward),
        opacity = const(DiscoveredMarkerStyle.HALO_OPACITY),
    )

    // Discovered stops: single source styled by PropertyPrimaryMode (white inner halo + dark ink ring)
    CircleLayer(
        id = idPrefix + DiscoveredStopsRingLayer,
        source = discoveredStopsSource,
        radius = const(DiscoveredMarkerStyle.Stop.ringRadius * scale),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(DiscoveredMarkerStyle.RingOutlineWidth * scale),
    )
    CircleLayer(
        id = idPrefix + DiscoveredStopsLayer,
        source = discoveredStopsSource,
        radius = const(DiscoveredMarkerStyle.Stop.coreRadius * scale),
        color = primaryModeColor,
    )

    // Multi-mode hubs & stations: 25%+ larger double-ring hub halo styled by PropertyPrimaryMode
    CircleLayer(
        id = idPrefix + DiscoveredStationsOuterRingLayer,
        source = discoveredStationsSource,
        radius = const(DiscoveredMarkerStyle.Station.ringRadius * scale),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(DiscoveredMarkerStyle.RingOutlineWidth * scale),
    )
    CircleLayer(
        id = idPrefix + DiscoveredStationsLayer,
        source = discoveredStationsSource,
        radius = const(DiscoveredMarkerStyle.Station.coreRadius * scale),
        color = primaryModeColor,
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(DiscoveredMarkerStyle.Station.coreOutlineWidth * scale),
    )
    CircleLayer(
        id = idPrefix + DiscoveredStationsCenterPipLayer,
        source = discoveredStationsSource,
        radius = const(DiscoveredMarkerStyle.Station.pipRadius * scale),
        color = const(colors.surface),
    )
}

@Composable
private fun UserLocationPuckLayers(
    userCollection: FeatureCollection<Point, JsonObject>,
    colors: HelStopColors,
) {
    val userSource = rememberGeoJsonSource(data = GeoJsonData.Features(userCollection))

    CircleLayer(
        id = UserHaloLayer,
        source = userSource,
        radius = const(16.dp),
        color = const(colors.modeBus),
        opacity = const(0.16f),
        strokeColor = const(colors.modeBus),
        strokeWidth = const(1.dp),
    )
    CircleLayer(
        id = UserRingLayer,
        source = userSource,
        radius = const(8.5.dp),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(1.5.dp),
    )
    CircleLayer(
        id = UserPuckLayer,
        source = userSource,
        radius = const(5.dp),
        color = const(colors.modeBus),
    )
}

/** The fill of the feature's **Transport Mode**, or [unknown] when it has none. */
internal fun HelStopColors.primaryModeColorExpression(unknown: Color): Expression<ColorValue> = switch(
    input = feature[PropertyPrimaryMode],
    cases = TransitMode.entries.map { case(label = it.name, output = const(modeColors(it).fill)) }.toTypedArray(),
    fallback = const(unknown),
)

private const val SELECTED_PIN_SCALE = 1.25f
private val SelectedItemFlight = 450.milliseconds
private val EaseOut = CubicBezier(x1 = 0.0, y1 = 0.0, x2 = 0.58, y2 = 1.0)

/** Keeps the attribution text clear of a map button at the other side. */
private val MapButtonSpace = 64.dp

private const val TerritoriesUnclaimedFillLayer = "helstop-territories-unclaimed-fill"
private const val TerritoriesUnclaimedBorderLayer = "helstop-territories-unclaimed-border"
private const val TerritoriesInProgressFillLayer = "helstop-territories-in-progress-fill"
private const val TerritoriesInProgressBorderLayer = "helstop-territories-in-progress-border"
private const val TerritoriesClaimedFillLayer = "helstop-territories-claimed-fill"
private const val TerritoriesClaimedBorderLayer = "helstop-territories-claimed-border"
private const val TerritoriesHighlightedFillLayer = "helstop-territories-highlighted-fill"
private const val TerritoriesHighlightedBorderLayer = "helstop-territories-highlighted-border"
private const val JourneyTrailInkCasingLayer = "helstop-journey-trail-ink-casing"
private const val JourneyTrailCasingLayer = "helstop-journey-trail-casing"
private const val JourneyTrailLayer = "helstop-journey-trail"
private const val UndiscoveredGlintLayer = "helstop-undiscovered-glint"
private const val UndiscoveredLayer = "helstop-undiscovered-stops"
private const val NewlyDiscoveredStopsHaloLayer = "helstop-newly-discovered-stops-halo"
private const val NewlyDiscoveredStationsHaloLayer = "helstop-newly-discovered-stations-halo"
private const val DiscoveredStopsRingLayer = "helstop-discovered-stops-ring"
private const val DiscoveredStopsLayer = "helstop-discovered-stops"
private const val DiscoveredStationsOuterRingLayer = "helstop-discovered-stations-outer"
private const val DiscoveredStationsLayer = "helstop-discovered-stations"
private const val DiscoveredStationsCenterPipLayer = "helstop-discovered-stations-pip"
private const val UserHaloLayer = "helstop-user-location-halo"
private const val UserRingLayer = "helstop-user-location-ring"
private const val UserPuckLayer = "helstop-user-location-puck"

internal val ClickableStopLayerIds = setOf(
    UndiscoveredLayer,
    DiscoveredStopsLayer,
    DiscoveredStationsLayer,
)
