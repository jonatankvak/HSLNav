package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

fun sampleTransitLocation(
    id: String = "HSL:1000103",
    name: String = "Rautatientori",
    position: GeoPoint = HelsinkiTestCoordinates.Rautatientori,
    kind: TransitLocationKind = TransitLocationKind.STATION,
    modes: Set<TransitMode> = setOf(TransitMode.METRO),
): TransitLocation = TransitLocation(
    id = id,
    name = name,
    position = position,
    kind = kind,
    modes = modes,
)

fun rautatientoriStation(): TransitLocation = sampleTransitLocation(
    id = "HSL:1000103",
    name = "Rautatientori",
    position = HelsinkiTestCoordinates.Rautatientori,
    kind = TransitLocationKind.STATION,
    modes = setOf(TransitMode.METRO),
)

fun kamppiStation(): TransitLocation = sampleTransitLocation(
    id = "HSL:1000102",
    name = "Kamppi",
    position = HelsinkiTestCoordinates.Kamppi,
    kind = TransitLocationKind.STATION,
    modes = setOf(TransitMode.METRO),
)

fun lasipalatsiStop(): TransitLocation = sampleTransitLocation(
    id = "HSL:1020444",
    name = "Lasipalatsi",
    position = HelsinkiTestCoordinates.Lasipalatsi,
    kind = TransitLocationKind.STOP,
    modes = setOf(TransitMode.TRAM, TransitMode.BUS),
)

fun pasilaStation(): TransitLocation = sampleTransitLocation(
    id = "HSL:1000202",
    name = "Pasila",
    position = HelsinkiTestCoordinates.Pasila,
    kind = TransitLocationKind.STATION,
    modes = setOf(TransitMode.COMMUTER_RAIL),
)

fun kauppatoriFerryStop(): TransitLocation = sampleTransitLocation(
    id = "HSL:1030701",
    name = "Kauppatori",
    position = HelsinkiTestCoordinates.Kauppatori,
    kind = TransitLocationKind.STOP,
    modes = setOf(TransitMode.FERRY),
)

fun sampleNearbyTransitItem(
    location: TransitLocation = rautatientoriStation(),
    walkingDistanceMeters: Int = 120,
    parentStation: TransitLocation? = null,
): NearbyTransitItem = NearbyTransitItem(
    location = location,
    walkingDistanceMeters = walkingDistanceMeters,
    parentStation = parentStation,
)

fun sampleCentralHelsinkiNearbyItems(): List<NearbyTransitItem> = listOf(
    sampleNearbyTransitItem(
        location = rautatientoriStation(),
        walkingDistanceMeters = 120,
    ),
    sampleNearbyTransitItem(
        location = lasipalatsiStop(),
        walkingDistanceMeters = 190,
    ),
)

fun sampleJourneyVisitedStop(
    location: TransitLocation = rautatientoriStation(),
    visitedAtEpochMillis: Long = DEFAULT_STOP_VISITED_EPOCH_MILLIS,
    parentStation: TransitLocation? = null,
): JourneyVisitedStop = JourneyVisitedStop(
    stopId = location.id,
    stopName = location.name,
    stopPosition = location.position,
    stopKind = location.kind,
    modes = location.modes,
    visitedAtEpochMillis = visitedAtEpochMillis,
    parentStationId = parentStation?.id,
    parentStationName = parentStation?.name,
    parentStationPosition = parentStation?.position,
)

fun sampleModeStopCatalog(
    mode: TrackedMode = TrackedMode.METRO,
    locations: List<TransitLocation> = listOf(rautatientoriStation(), kamppiStation()),
    updatedAtEpochMillis: Long = DEFAULT_CATALOG_UPDATED_EPOCH_MILLIS,
    source: ModeStopCatalogSource = ModeStopCatalogSource.OFFLINE_FALLBACK,
): ModeStopCatalog = ModeStopCatalog(
    mode = mode,
    locations = locations,
    updatedAtEpochMillis = updatedAtEpochMillis,
    source = source,
)

private const val DEFAULT_STOP_VISITED_EPOCH_MILLIS: Long = 12_000L
private const val DEFAULT_CATALOG_UPDATED_EPOCH_MILLIS: Long = 1_000L
