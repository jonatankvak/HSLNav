package com.proj.hslnav.core.data.simulated

import com.proj.hslnav.core.common.coroutines.IoDispatcher
import com.proj.hslnav.core.data.BundledFile
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.SimulatedJourney
import com.proj.hslnav.core.model.SimulatedJourneyStop
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val RESOURCE_PATH = "simulated/simulated_journeys.json"

/**
 * Reads the curated Simulated Journeys. Their Stops, Stations, and paths come from HSL's published
 * GTFS feed, so discoveries keep the same IDs that Digitransit returns.
 */
@Singleton
class BundledSimulatedJourneyAssetSource @Inject constructor(
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    private val simulatedJourneys = BundledFile(RESOURCE_PATH, dispatcher) { text ->
        Json.decodeFromString<List<SimulatedJourneyDto>>(text).map(SimulatedJourneyDto::toDomain)
    }

    suspend fun getSimulatedJourneys(): List<SimulatedJourney> = simulatedJourneys.get()
}

@Serializable
private data class SimulatedJourneyDto(
    val id: String,
    val title: String,
    val description: String,
    val mode: String,
    val stops: List<StopDto>,
    val path: List<List<Double>>,
) {
    fun toDomain(): SimulatedJourney {
        val transitMode = requireNotNull(mode.toTransitModeOrNull()) { "Unknown mode '$mode' in '$id'." }
        return SimulatedJourney(
            id = id,
            title = title,
            description = description,
            mode = transitMode,
            stops = stops.map { stop ->
                SimulatedJourneyStop(
                    location = TransitLocation(
                        id = stop.id,
                        name = stop.name,
                        position = GeoPoint(stop.lat, stop.lon),
                        kind = TransitLocationKind.STOP,
                        modes = setOf(transitMode),
                    ),
                    parentStation = stop.station?.toDomain(transitMode),
                    pathIndex = stop.pathIndex,
                )
            },
            path = path.map { (lat, lon) -> GeoPoint(lat, lon) },
        )
    }
}

@Serializable
private data class StopDto(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val pathIndex: Int,
    val station: StationDto? = null,
)

@Serializable
private data class StationDto(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
) {
    fun toDomain(mode: TransitMode): TransitLocation = TransitLocation(
        id = id,
        name = name,
        position = GeoPoint(lat, lon),
        kind = TransitLocationKind.STATION,
        modes = setOf(mode),
    )
}
