package com.proj.hslnav.core.data.recording

import com.proj.hslnav.core.data.rides.OfflinePeriod
import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.data.toTransitLocationKind
import com.proj.hslnav.core.data.toTransitModeOrNull
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.DateTimeException
import java.time.LocalDate

/**
 * Reconstructs a [RideLog] from a field recording's JSONL lines so any real trip recorded on a
 * phone can be replayed directly through [com.proj.hslnav.core.data.rides.RideMatcher].
 */
object FieldRecordingReplay {
    /**
     * Reconstructs a [RideLog] from JSONL [lines]. When [journeyId] is provided, fixes, vehicle
     * sightings, and offline periods are sliced to that journey's recorded start/end window.
     */
    fun parseRideLog(
        lines: Sequence<String>,
        isFinished: Boolean = true,
        journeyId: String? = null,
    ): RideLog {
        val events = lines
            .map(String::trim)
            .filter(String::isNotEmpty)
            .mapNotNull { line ->
                runCatching { FieldRecordingJson.decodeFromString(FieldRecordingEvent.serializer(), line) }.getOrNull()
            }
            .toList()

        val window = if (journeyId != null) {
            resolveJourneyWindow(events, journeyId) ?: return RideLog(
                fixes = emptyList(),
                vehicleSightings = emptyList(),
                offlinePeriods = emptyList(),
                nowEpochMillis = 0L,
                isFinished = isFinished,
            )
        } else {
            null
        }
        val tripsById = hashMapOf<Pair<String, String>, VehicleTrip>()
        val tripsByKey = hashMapOf<TripLookupKey, VehicleTrip>()
        events.filterIsInstance<FieldRecordingEvent.TripLookup>().forEach { lookup ->
            val trip = lookup.toVehicleTripOrNull() ?: return@forEach
            tripsById[trip.id to trip.serviceDate.toString()] = trip
            tripsByKey[TripLookupKey(lookup.routeId, lookup.dir, lookup.startTime, lookup.serviceDate)] = trip
        }

        val fixes = extractPlayerFixes(events, window)
        val sightings = events
            .filterIsInstance<FieldRecordingEvent.VehiclePosition>()
            .filter { pos -> window == null || pos.posAtMs in window }
            .mapNotNull { pos -> pos.toLiveVehicleOrNull(tripsById, tripsByKey) }
            .sortedBy(LiveVehicle::positionAtEpochMillis)
        val offlinePeriods = collapseOfflinePeriods(events, journeyId)

        val nowMillis = listOfNotNull(
            window?.last?.takeUnless { it == Long.MAX_VALUE },
            fixes.lastOrNull()?.atEpochMillis,
            sightings.lastOrNull()?.positionAtEpochMillis,
            events.maxOfOrNull(FieldRecordingEvent::ts).takeIf { journeyId == null },
        ).maxOrNull() ?: 0L

        return RideLog(
            fixes = fixes,
            vehicleSightings = sightings,
            offlinePeriods = offlinePeriods,
            nowEpochMillis = nowMillis,
            isFinished = isFinished,
        )
    }

    private fun resolveJourneyWindow(events: List<FieldRecordingEvent>, journeyId: String): LongRange? {
        val ongoingEvents = events
            .filterIsInstance<FieldRecordingEvent.OngoingEvent>()
            .filter { it.journeyId == journeyId }
        if (ongoingEvents.isEmpty()) return null
        val startedAt = ongoingEvents.firstOrNull { it.action == "start" }?.ts
            ?: ongoingEvents.minOf(FieldRecordingEvent::ts)
        val endedAt = ongoingEvents
            .lastOrNull { it.action in TERMINAL_WINDOW_ACTIONS }
            ?.ts
            ?: Long.MAX_VALUE
        return startedAt..maxOf(startedAt, endedAt)
    }

    private val TERMINAL_WINDOW_ACTIONS = setOf("finish", "auto_end", "accepted", "ended_no_rides")

    internal data class TripLookupKey(
        val routeId: String,
        val directionId: Int,
        val startTime: String,
        val serviceDate: String,
    )
}

private fun extractPlayerFixes(
    events: List<FieldRecordingEvent>,
    window: LongRange?,
): List<PlayerFix> = events
    .filterIsInstance<FieldRecordingEvent.LocationRaw>()
    .filter { raw ->
        raw.accepted &&
            raw.lat != null &&
            raw.lon != null &&
            raw.accuracyM != null &&
            (window == null || raw.fixAtMs in window)
    }
    .map { raw ->
        PlayerFix(
            position = GeoPoint(requireNotNull(raw.lat), requireNotNull(raw.lon)),
            accuracyMeters = requireNotNull(raw.accuracyM),
            atEpochMillis = raw.fixAtMs,
            isFake = raw.isMock,
        )
    }
    .sortedBy(PlayerFix::atEpochMillis)

private fun collapseOfflinePeriods(
    events: List<FieldRecordingEvent>,
    journeyId: String?,
): List<OfflinePeriod> {
    val offlineByStart = linkedMapOf<Long, Long?>()
    events
        .filterIsInstance<FieldRecordingEvent.OfflinePeriod>()
        .filter { journeyId == null || it.journeyId == journeyId }
        .forEach { period ->
            val start = period.startedAtMs ?: return@forEach
            val existing = offlineByStart[start]
            offlineByStart[start] = period.endedAtMs ?: existing
        }
    return offlineByStart
        .map { (start, end) -> OfflinePeriod(startedAtEpochMillis = start, endedAtEpochMillis = end) }
        .sortedBy(OfflinePeriod::startedAtEpochMillis)
}

private fun FieldRecordingEvent.TripLookup.toVehicleTripOrNull(): VehicleTrip? {
    val id = tripId
    val recordedStops = stops?.takeIf(List<RecordedTripStop>::isNotEmpty)
    val date = try {
        LocalDate.parse(serviceDate)
    } catch (_: DateTimeException) {
        null
    }
    return if (id != null && recordedStops != null && date != null) {
        VehicleTrip(
            id = id,
            serviceDate = date,
            stops = recordedStops.map(RecordedTripStop::toDomain),
        )
    } else {
        null
    }
}

private fun RecordedTripStop.toDomain(): VehicleTripStop = VehicleTripStop(
    location = TransitLocation(
        id = id,
        name = name,
        position = GeoPoint(lat, lon),
        kind = kind.toTransitLocationKind(),
        modes = modes.mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull)
            .ifEmpty { linkedSetOf(TransitMode.OTHER) },
    ),
    parentStation = parentId?.let { stationId ->
        TransitLocation(
            id = stationId,
            name = parentName ?: name,
            position = GeoPoint(parentLat ?: lat, parentLon ?: lon),
            kind = TransitLocationKind.STATION,
            modes = parentModes.orEmpty().mapNotNullTo(linkedSetOf(), String::toTransitModeOrNull),
        )
    },
)

private fun FieldRecordingEvent.VehiclePosition.toLiveVehicleOrNull(
    tripsById: Map<Pair<String, String>, VehicleTrip>,
    tripsByKey: Map<FieldRecordingReplay.TripLookupKey, VehicleTrip>,
): LiveVehicle? {
    val transitMode = mode.toTransitModeOrNull() ?: TransitMode.OTHER
    val source = runCatching { VehiclePositionSource.valueOf(src) }.getOrNull() ?: return null
    val resolvedTrip = tripId?.let { id -> serviceDate?.let { date -> tripsById[id to date] } }
        ?: startTime?.let { start ->
            serviceDate?.let { date ->
                tripsByKey[FieldRecordingReplay.TripLookupKey(routeId, dir, start, date)]
            }
        }
    return LiveVehicle(
        id = LiveVehicleId(op, veh),
        mode = transitMode,
        routeId = routeId,
        routeName = routeName,
        directionId = dir,
        position = GeoPoint(lat, lon),
        positionSource = source,
        positionAtEpochMillis = posAtMs,
        currentStopId = curStopId,
        nextStopId = nextStopId,
        trip = resolvedTrip,
    )
}
