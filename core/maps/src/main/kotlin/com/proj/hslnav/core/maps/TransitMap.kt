package com.proj.hslnav.core.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavColors
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitMode
import kotlin.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.case
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.value.ColorValue
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point

const val OpenFreeMapPositronStyleUri = "https://tiles.openfreemap.org/styles/positron"
const val OpenFreeMapLibertyStyleUri = "https://tiles.openfreemap.org/styles/liberty"
const val DefaultMapZoom = 13.2

val HelsinkiCenter = GeoPoint(latitude = 60.1699, longitude = 24.9384)

@Composable
fun TransitMap(
    items: List<TransitMapItem>,
    userPosition: GeoPoint?,
    recenterRequest: Int,
    modifier: Modifier = Modifier,
    territories: List<TerritoryOverlay> = emptyList(),
    journeyTrails: List<JourneyTrail> = emptyList(),
    activeJourneyTrail: JourneyTrail? = null,
    styleUri: String = OpenFreeMapLibertyStyleUri,
    onItemClick: ((String) -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    val reducedMotion = rememberReducedMotionEnabled()
    val scope = rememberCoroutineScope()
    val currentOnItemClick by rememberUpdatedState(onItemClick)
    val initialCenter = remember { userPosition ?: HelsinkiCenter }
    val itemBuckets = remember(items) { items.partitionToFeatureCollections() }
    val territoryBuckets = remember(territories) { territories.partitionToFeatureCollections() }
    val trailCollection = remember(journeyTrails) { journeyTrails.toTrailFeatureCollection() }
    val activeTrailCollection = remember(activeJourneyTrail) {
        listOfNotNull(activeJourneyTrail).toTrailFeatureCollection()
    }
    val userCollection = remember(userPosition) { userPosition.toUserFeatureCollection() }

    val mapState = rememberMapState(
        baseStyle = BaseStyle.Uri(styleUri),
        initialCameraPosition = CameraPosition(
            center = initialCenter.toPosition(),
            zoom = DefaultMapZoom,
        ),
    ) {
        TerritoryLayers(territoryBuckets, colors)
        JourneyTrailLayers(trailCollection, colors)
        ActiveJourneyTrailLayers(activeTrailCollection, colors)
        TransitLocationLayers(itemBuckets, colors)
        UserLocationPuckLayers(userCollection, colors)
    }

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
    LaunchedEffect(isLocated) {
        // Rotating or returning to the map keeps the restored camera.
        if (isLocated == wasLocated) return@LaunchedEffect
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
        if (recenterRequest != initialRecenterRequest) {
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

    var clickQueryJob by remember { mutableStateOf<Job?>(null) }
    val interactions = remember(mapState, scope) {
        MapInteractions {
            callbacks {
                click {
                    onEvent { event ->
                        val handler = currentOnItemClick ?: return@onEvent ClickResult.Pass
                        val hitRect = DpRect(
                            left = event.screenOffset.x - TapHitRadius,
                            top = event.screenOffset.y - TapHitRadius,
                            right = event.screenOffset.x + TapHitRadius,
                            bottom = event.screenOffset.y + TapHitRadius,
                        )
                        clickQueryJob?.cancel()
                        clickQueryJob = scope.launch {
                            val features = mapState.queryRenderedFeatures(
                                rect = hitRect,
                                layerIds = ClickableStopLayerIds,
                            )
                            val clickedId = pickNearestFeatureId(features, event.position)
                            if (clickedId != null) {
                                handler(clickedId)
                            }
                        }
                        ClickResult.Pass
                    }
                }
            }
        }
    }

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
    )
}

@Composable
private fun TerritoryLayers(
    buckets: TerritoryOverlayBuckets,
    colors: HslNavColors,
) {
    val unclaimedSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.unclaimed))
    val inProgressSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.inProgress))
    val claimedSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.claimed))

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
}

@Composable
private fun JourneyTrailLayers(
    trails: FeatureCollection<LineString, JsonObject>,
    colors: HslNavColors,
) {
    val trailSource = rememberGeoJsonSource(data = GeoJsonData.Features(trails))

    LineLayer(
        id = JourneyTrailInkCasingLayer,
        source = trailSource,
        color = const(colors.borderStrong),
        width = const(8.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = JourneyTrailCasingLayer,
        source = trailSource,
        color = const(colors.surface),
        width = const(6.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = JourneyTrailLayer,
        source = trailSource,
        color = const(colors.action),
        width = const(4.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
}

@Composable
private fun ActiveJourneyTrailLayers(
    activeTrail: FeatureCollection<LineString, JsonObject>,
    colors: HslNavColors,
) {
    val activeTrailSource = rememberGeoJsonSource(data = GeoJsonData.Features(activeTrail))

    LineLayer(
        id = ActiveJourneyTrailInkCasingLayer,
        source = activeTrailSource,
        color = const(colors.borderStrong),
        width = const(8.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = ActiveJourneyTrailCasingLayer,
        source = activeTrailSource,
        color = const(colors.surface),
        width = const(6.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = ActiveJourneyTrailLayer,
        source = activeTrailSource,
        color = const(colors.live),
        width = const(4.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
}

@Composable
private fun TransitLocationLayers(
    buckets: TransitMapItemBuckets,
    colors: HslNavColors,
) {
    val undiscoveredGlintSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.undiscoveredNearbyGlint))
    val undiscoveredSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.undiscovered))
    val discoveredStopsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStops))
    val discoveredStationsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStations))

    val primaryModeColor = remember(colors) { colors.primaryModeColorExpression() }
    val newlyDiscoveredFilter = remember { feature[PropertyNewlyDiscovered].asBoolean(const(false)) }

    // Subtle Reward Gold glint beacon behind up to 4 nearby undiscovered targets
    CircleLayer(
        id = UndiscoveredGlintLayer,
        source = undiscoveredGlintSource,
        radius = const(11.dp),
        color = const(colors.reward),
        opacity = const(0.24f),
        strokeColor = const(colors.reward),
        strokeWidth = const(1.5.dp),
    )

    // Hollow undiscovered stops: white fill + 2dp undiscoveredPin stroke
    CircleLayer(
        id = UndiscoveredLayer,
        source = undiscoveredSource,
        radius = const(4.5.dp),
        color = const(colors.surface),
        strokeColor = const(colors.undiscoveredPin),
        strokeWidth = const(2.dp),
    )

    // Gold celebration ripple halos for newly discovered stops/stations
    CircleLayer(
        id = NewlyDiscoveredStopsHaloLayer,
        source = discoveredStopsSource,
        filter = newlyDiscoveredFilter,
        radius = const(12.dp),
        color = const(colors.reward),
        opacity = const(0.26f),
    )
    CircleLayer(
        id = NewlyDiscoveredStationsHaloLayer,
        source = discoveredStationsSource,
        filter = newlyDiscoveredFilter,
        radius = const(15.dp),
        color = const(colors.reward),
        opacity = const(0.26f),
    )

    // Discovered stops: single source styled by PropertyPrimaryMode (white inner halo + dark ink ring)
    CircleLayer(
        id = DiscoveredStopsRingLayer,
        source = discoveredStopsSource,
        radius = const(7.5.dp),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(1.5.dp),
    )
    CircleLayer(
        id = DiscoveredStopsLayer,
        source = discoveredStopsSource,
        radius = const(5.dp),
        color = primaryModeColor,
    )

    // Multi-mode hubs & stations: 25%+ larger double-ring hub halo styled by PropertyPrimaryMode
    CircleLayer(
        id = DiscoveredStationsOuterRingLayer,
        source = discoveredStationsSource,
        radius = const(10.5.dp),
        color = const(colors.surface),
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(1.5.dp),
    )
    CircleLayer(
        id = DiscoveredStationsLayer,
        source = discoveredStationsSource,
        radius = const(7.5.dp),
        color = primaryModeColor,
        strokeColor = const(colors.borderStrong),
        strokeWidth = const(1.5.dp),
    )
    CircleLayer(
        id = DiscoveredStationsCenterPipLayer,
        source = discoveredStationsSource,
        radius = const(2.2.dp),
        color = const(colors.surface),
    )
}

@Composable
private fun UserLocationPuckLayers(
    userCollection: FeatureCollection<Point, JsonObject>,
    colors: HslNavColors,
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

private fun HslNavColors.primaryModeColorExpression(): Expression<ColorValue> = switch(
    input = feature[PropertyPrimaryMode],
    case(label = TransitMode.METRO.name, output = const(modeMetro)),
    case(label = TransitMode.TRAM.name, output = const(modeTram)),
    case(label = TransitMode.BUS.name, output = const(modeBus)),
    case(label = TransitMode.COMMUTER_RAIL.name, output = const(modeRail)),
    case(label = TransitMode.FERRY.name, output = const(modeFerry)),
    fallback = const(action),
)

// 24dp radius -> 48dp x 48dp minimum touch query box centered on each tap across all stop layers.
private val TapHitRadius = 24.dp

private const val TerritoriesUnclaimedFillLayer = "hslnav-territories-unclaimed-fill"
private const val TerritoriesUnclaimedBorderLayer = "hslnav-territories-unclaimed-border"
private const val TerritoriesInProgressFillLayer = "hslnav-territories-in-progress-fill"
private const val TerritoriesInProgressBorderLayer = "hslnav-territories-in-progress-border"
private const val TerritoriesClaimedFillLayer = "hslnav-territories-claimed-fill"
private const val TerritoriesClaimedBorderLayer = "hslnav-territories-claimed-border"
private const val JourneyTrailInkCasingLayer = "hslnav-journey-trail-ink-casing"
private const val JourneyTrailCasingLayer = "hslnav-journey-trail-casing"
private const val JourneyTrailLayer = "hslnav-journey-trail"
private const val ActiveJourneyTrailInkCasingLayer = "hslnav-active-journey-trail-ink-casing"
private const val ActiveJourneyTrailCasingLayer = "hslnav-active-journey-trail-casing"
private const val ActiveJourneyTrailLayer = "hslnav-active-journey-trail"
private const val UndiscoveredGlintLayer = "hslnav-undiscovered-glint"
private const val UndiscoveredLayer = "hslnav-undiscovered-stops"
private const val NewlyDiscoveredStopsHaloLayer = "hslnav-newly-discovered-stops-halo"
private const val NewlyDiscoveredStationsHaloLayer = "hslnav-newly-discovered-stations-halo"
private const val DiscoveredStopsRingLayer = "hslnav-discovered-stops-ring"
private const val DiscoveredStopsLayer = "hslnav-discovered-stops"
private const val DiscoveredStationsOuterRingLayer = "hslnav-discovered-stations-outer"
private const val DiscoveredStationsLayer = "hslnav-discovered-stations"
private const val DiscoveredStationsCenterPipLayer = "hslnav-discovered-stations-pip"
private const val UserHaloLayer = "hslnav-user-location-halo"
private const val UserRingLayer = "hslnav-user-location-ring"
private const val UserPuckLayer = "hslnav-user-location-puck"

private val ClickableStopLayerIds = setOf(
    UndiscoveredLayer,
    DiscoveredStopsLayer,
    DiscoveredStationsLayer,
)
