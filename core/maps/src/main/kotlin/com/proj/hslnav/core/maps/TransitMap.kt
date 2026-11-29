package com.proj.hslnav.core.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavColors
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.GeoPoint
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Geometry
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
    styleUri: String = OpenFreeMapPositronStyleUri,
    onItemClick: ((String) -> Unit)? = null,
) {
    val colors = HslNavTheme.colors
    val initialCenter = remember { userPosition ?: HelsinkiCenter }
    val itemBuckets = remember(items) { items.partitionToFeatureCollections() }
    val territoryBuckets = remember(territories) { territories.partitionToFeatureCollections() }
    val trailCollection = remember(journeyTrails) { journeyTrails.toTrailFeatureCollection() }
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
        TransitLocationLayers(itemBuckets, colors, onItemClick)
        UserLocationPuckLayers(userCollection, colors)
    }

    var hasCenteredOnUser by remember { mutableStateOf(false) }
    LaunchedEffect(userPosition) {
        if (userPosition != null && !hasCenteredOnUser) {
            mapState.animateCamera(
                CameraUpdate(
                    center = userPosition.toPosition(),
                    zoom = DefaultMapZoom,
                ),
            )
            hasCenteredOnUser = true
        }
    }
    LaunchedEffect(recenterRequest) {
        if (recenterRequest > 0) {
            val target = userPosition ?: HelsinkiCenter
            mapState.animateCamera(
                CameraUpdate(
                    center = target.toPosition(),
                    zoom = DefaultMapZoom,
                ),
            )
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

    LineLayer(
        id = TerritoriesUnclaimedBorderLayer,
        source = unclaimedSource,
        color = const(colors.hairline),
        width = const(1.dp),
        dasharray = const(listOf(4f, 3f)),
    )

    FillLayer(
        id = TerritoriesInProgressFillLayer,
        source = inProgressSource,
        color = const(colors.accent),
        opacity = const(0.07f),
    )
    LineLayer(
        id = TerritoriesInProgressBorderLayer,
        source = inProgressSource,
        color = const(colors.accent),
        opacity = const(0.30f),
        width = const(1.dp),
    )

    FillLayer(
        id = TerritoriesClaimedFillLayer,
        source = claimedSource,
        color = const(colors.accent),
        opacity = const(0.15f),
    )
    LineLayer(
        id = TerritoriesClaimedBorderLayer,
        source = claimedSource,
        color = const(colors.accent),
        opacity = const(0.55f),
        width = const(1.5.dp),
    )
}

@Composable
private fun JourneyTrailLayers(
    trails: FeatureCollection<LineString, JsonObject>,
    colors: HslNavColors,
) {
    val trailSource = rememberGeoJsonSource(data = GeoJsonData.Features(trails))

    LineLayer(
        id = JourneyTrailCasingLayer,
        source = trailSource,
        color = const(colors.surface),
        width = const(5.5.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
    LineLayer(
        id = JourneyTrailLayer,
        source = trailSource,
        color = const(colors.accent),
        width = const(3.5.dp),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )
}

@Composable
private fun TransitLocationLayers(
    buckets: TransitMapItemBuckets,
    colors: HslNavColors,
    onItemClick: ((String) -> Unit)?,
) {
    val undiscoveredSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.undiscovered))
    val newlyDiscoveredStopsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.newlyDiscoveredStops))
    val newlyDiscoveredStationsSource =
        rememberGeoJsonSource(data = GeoJsonData.Features(buckets.newlyDiscoveredStations))
    val discoveredStopsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStops))
    val discoveredStationsSource = rememberGeoJsonSource(data = GeoJsonData.Features(buckets.discoveredStations))

    val clickHandler: (List<Feature<Geometry, JsonObject?>>) -> ClickResult = { features ->
        val clickedId = features.firstOrNull()?.properties?.get(PropertyId)?.jsonPrimitive?.contentOrNull
        if (onItemClick != null && clickedId != null) {
            onItemClick(clickedId)
            ClickResult.Consume
        } else {
            ClickResult.Pass
        }
    }

    CircleLayer(
        id = UndiscoveredLayer,
        source = undiscoveredSource,
        radius = const(3.5.dp),
        color = const(colors.surface),
        strokeColor = const(colors.undiscoveredPin),
        strokeWidth = const(1.5.dp),
        hitPadding = 16.dp,
        onClick = { features -> clickHandler(features) },
    )

    CircleLayer(
        id = NewlyDiscoveredStopsHaloLayer,
        source = newlyDiscoveredStopsSource,
        radius = const(10.dp),
        color = const(colors.accent),
        opacity = const(0.20f),
    )
    CircleLayer(
        id = NewlyDiscoveredStationsHaloLayer,
        source = newlyDiscoveredStationsSource,
        radius = const(12.dp),
        color = const(colors.accent),
        opacity = const(0.20f),
    )

    CircleLayer(
        id = DiscoveredStopsLayer,
        source = discoveredStopsSource,
        radius = const(5.dp),
        color = const(colors.accent),
        strokeColor = const(colors.surface),
        strokeWidth = const(1.5.dp),
        hitPadding = 16.dp,
        onClick = { features -> clickHandler(features) },
    )
    CircleLayer(
        id = DiscoveredStationsLayer,
        source = discoveredStationsSource,
        radius = const(7.dp),
        color = const(colors.accent),
        strokeColor = const(colors.surface),
        strokeWidth = const(2.dp),
        hitPadding = 16.dp,
        onClick = { features -> clickHandler(features) },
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
        radius = const(14.dp),
        color = const(colors.accent),
        opacity = const(0.16f),
    )
    CircleLayer(
        id = UserPuckLayer,
        source = userSource,
        radius = const(6.5.dp),
        color = const(colors.accent),
        strokeColor = const(colors.surface),
        strokeWidth = const(2.5.dp),
    )
}

private const val TerritoriesUnclaimedBorderLayer = "hslnav-territories-unclaimed-border"
private const val TerritoriesInProgressFillLayer = "hslnav-territories-in-progress-fill"
private const val TerritoriesInProgressBorderLayer = "hslnav-territories-in-progress-border"
private const val TerritoriesClaimedFillLayer = "hslnav-territories-claimed-fill"
private const val TerritoriesClaimedBorderLayer = "hslnav-territories-claimed-border"
private const val JourneyTrailCasingLayer = "hslnav-journey-trail-casing"
private const val JourneyTrailLayer = "hslnav-journey-trail"
private const val UndiscoveredLayer = "hslnav-undiscovered-stops"
private const val NewlyDiscoveredStopsHaloLayer = "hslnav-newly-discovered-stops-halo"
private const val NewlyDiscoveredStationsHaloLayer = "hslnav-newly-discovered-stations-halo"
private const val DiscoveredStopsLayer = "hslnav-discovered-stops"
private const val DiscoveredStationsLayer = "hslnav-discovered-stations"
private const val UserHaloLayer = "hslnav-user-location-halo"
private const val UserPuckLayer = "hslnav-user-location-puck"
