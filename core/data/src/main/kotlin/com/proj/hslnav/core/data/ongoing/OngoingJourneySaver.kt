package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import android.util.Log
import com.proj.hslnav.core.data.rides.OfflinePeriod
import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOfflinePeriod
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourney
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.database.ongoing.StoredPlayerFix
import com.proj.hslnav.core.database.ongoing.StoredVehicleAnswer
import com.proj.hslnav.core.database.ongoing.StoredVehicleSighting
import com.proj.hslnav.core.database.ongoing.StoredVehicleTrip
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import java.time.DateTimeException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SavedOngoingJourney(val log: OngoingJourneyLog, val outcome: OngoingJourneyOutcome?)

/**
 * Saves the **Ongoing Journey** in small steps. When saving fails, for example because the phone is
 * full, tracking goes on in memory. Locations, vehicles and offline periods are tried again with the
 * next step. Not thread-safe.
 */
internal class OngoingJourneySaver(
    private val store: OngoingJourneyStore,
    private val dispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(store: OngoingJourneyStore) : this(store, Dispatchers.Default)

    private val unsavedFixes = mutableListOf<PlayerFix>()
    private val unsavedSightings = mutableListOf<LiveVehicle>()
    private val savedTrips = hashSetOf<Pair<String, LocalDate>>()
    private var savedOfflinePeriods = emptyList<OfflinePeriod>()

    /** Skips what cannot be read, because failing here would close the app at every start. */
    suspend fun load(): SavedOngoingJourney? {
        val stored = try {
            store.load()
        } catch (failure: SQLException) {
            Log.e("OngoingJourney", "The saved journey cannot be read", failure)
            null
        } ?: return null
        return withContext(dispatcher) {
            val outcome = stored.info.outcome?.let { text ->
                readOrNull { decodeOutcome(text) } ?: OngoingJourneyOutcome(null, emptyList())
            }
            SavedOngoingJourney(stored.toLog(), outcome)
        }
    }

    suspend fun create(log: OngoingJourneyLog) {
        store.create(log.toInfo(outcome = null))
        unsavedFixes.clear()
        unsavedSightings.clear()
        savedTrips.clear()
        savedOfflinePeriods = emptyList()
    }

    fun add(fix: PlayerFix) {
        unsavedFixes += fix
    }

    fun add(sightings: List<LiveVehicle>) {
        unsavedSightings += sightings
    }

    suspend fun flush(journeyId: String): Boolean {
        if (unsavedFixes.isEmpty() && unsavedSightings.isEmpty()) return true
        val trips = unsavedSightings.mapNotNull(LiveVehicle::trip).distinctBy { it.id to it.serviceDate }
            .filter { (it.id to it.serviceDate) !in savedTrips }
        return trySaving {
            store.append(
                journeyId = journeyId,
                fixes = unsavedFixes.map(PlayerFix::toStored),
                sightings = unsavedSightings.map(LiveVehicle::toStored),
                trips = trips.map {
                    StoredVehicleTrip(it.id, it.serviceDate.toString(), encodeTripStops(it.stops))
                },
            )
            unsavedFixes.clear()
            unsavedSightings.clear()
            trips.mapTo(savedTrips) { it.id to it.serviceDate }
        }
    }

    suspend fun saveOfflinePeriods(log: OngoingJourneyLog): Boolean {
        val periods = log.offlinePeriods
        if (periods == savedOfflinePeriods) return true
        return trySaving {
            store.replaceOfflinePeriods(
                journeyId = log.id,
                periods = periods.map { StoredOfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
            )
            savedOfflinePeriods = periods
        }
    }

    suspend fun saveAnswer(journeyId: String, answer: VehicleAnswer): Boolean = trySaving {
        store.addAnswer(
            journeyId = journeyId,
            answer = StoredVehicleAnswer(
                rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
                offeredVehicles = answer.offered.mapTo(linkedSetOf(), LiveVehicleId::toText),
                chosenVehicle = answer.chosen?.toText(),
            ),
        )
    }

    suspend fun saveInfo(log: OngoingJourneyLog, outcome: OngoingJourneyOutcome?): Boolean = trySaving {
        store.updateInfo(log.toInfo(outcome))
        if (outcome != null) store.deleteVehicles(log.id)
    }

    suspend fun delete(journeyId: String): Boolean = trySaving { store.delete(journeyId) }

    private inline fun trySaving(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (_: SQLException) {
        false
    }
}

private fun OngoingJourneyLog.toInfo(outcome: OngoingJourneyOutcome?) = StoredOngoingJourneyInfo(
    id = id,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    outcome = outcome?.encode(),
)

private fun StoredOngoingJourney.toLog(): OngoingJourneyLog {
    val tripsByKey = trips.associate { trip ->
        (trip.tripId to trip.serviceDate) to readOrNull {
            VehicleTrip(trip.tripId, LocalDate.parse(trip.serviceDate), decodeTripStops(trip.stops))
        }
    }
    return OngoingJourneyLog(
        id = info.id,
        startedAtEpochMillis = info.startedAtEpochMillis,
        finishedAtEpochMillis = info.finishedAtEpochMillis,
        fixes = fixes.map {
            PlayerFix(GeoPoint(it.latitude, it.longitude), it.accuracyMeters, it.atEpochMillis, it.isFake)
        },
        sightings = sightings.mapNotNull { sighting ->
            readOrNull { sighting.toLiveVehicle(tripsByKey[sighting.tripId to sighting.serviceDate]) }
        },
        offlinePeriods = offlinePeriods.map { OfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
        answers = answers.mapNotNull { answer ->
            readOrNull {
                VehicleAnswer(
                    rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
                    offered = answer.offeredVehicles.mapTo(linkedSetOf(), String::toVehicleId),
                    chosen = answer.chosenVehicle?.toVehicleId(),
                )
            }
        },
    )
}

/** Null when another app version saved something this one does not know. */
private inline fun <T> readOrNull(read: () -> T): T? = try {
    read()
} catch (_: IllegalArgumentException) {
    null
} catch (_: DateTimeException) {
    null
}

private fun PlayerFix.toStored() = StoredPlayerFix(
    latitude = position.latitude,
    longitude = position.longitude,
    accuracyMeters = accuracyMeters,
    atEpochMillis = atEpochMillis,
    isFake = isFake,
)

private fun LiveVehicle.toStored() = StoredVehicleSighting(
    operatorId = id.operatorId,
    vehicleNumber = id.vehicleNumber,
    mode = mode.name,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    latitude = position.latitude,
    longitude = position.longitude,
    positionSource = positionSource.name,
    atEpochMillis = positionAtEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    tripId = trip?.id,
    serviceDate = trip?.serviceDate?.toString(),
)

private fun StoredVehicleSighting.toLiveVehicle(trip: VehicleTrip?) = LiveVehicle(
    id = LiveVehicleId(operatorId, vehicleNumber),
    mode = TransitMode.valueOf(mode),
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    position = GeoPoint(latitude, longitude),
    positionSource = VehiclePositionSource.valueOf(positionSource),
    positionAtEpochMillis = atEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    trip = trip,
)

private fun LiveVehicleId.toText() = "$operatorId/$vehicleNumber"

private fun String.toVehicleId() = LiveVehicleId(substringBefore('/').toInt(), substringAfter('/').toInt())
