package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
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
import java.time.LocalDate
import javax.inject.Inject

internal data class SavedOngoingJourney(val log: OngoingJourneyLog, val outcome: OngoingJourneyOutcome?)

/**
 * Saves the **Ongoing Journey** in small steps. When saving fails, for example because the phone is
 * full, tracking goes on in memory and the same data is tried again with the next step. Not
 * thread-safe.
 */
internal class OngoingJourneySaver @Inject constructor(private val store: OngoingJourneyStore) {
    private val unsavedFixes = mutableListOf<PlayerFix>()
    private val unsavedSightings = mutableListOf<LiveVehicle>()
    private val savedTrips = hashSetOf<Pair<String, LocalDate>>()

    suspend fun load(): SavedOngoingJourney? = store.load()?.let { stored ->
        savedTrips.clear()
        stored.trips.mapTo(savedTrips) { it.tripId to LocalDate.parse(it.serviceDate) }
        SavedOngoingJourney(stored.toLog(), stored.info.outcome?.let(::decodeOutcome))
    }

    suspend fun create(log: OngoingJourneyLog) {
        store.create(log.toInfo(outcome = null))
        unsavedFixes.clear()
        unsavedSightings.clear()
        savedTrips.clear()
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

    suspend fun saveOfflinePeriods(log: OngoingJourneyLog): Boolean = trySaving {
        store.replaceOfflinePeriods(
            journeyId = log.id,
            periods = log.offlinePeriods.map { StoredOfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
        )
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
        val serviceDate = LocalDate.parse(trip.serviceDate)
        (trip.tripId to trip.serviceDate) to VehicleTrip(trip.tripId, serviceDate, decodeTripStops(trip.stops))
    }
    return OngoingJourneyLog(
        id = info.id,
        startedAtEpochMillis = info.startedAtEpochMillis,
        finishedAtEpochMillis = info.finishedAtEpochMillis,
        fixes = fixes.map {
            PlayerFix(GeoPoint(it.latitude, it.longitude), it.accuracyMeters, it.atEpochMillis, it.isFake)
        },
        sightings = sightings.map { it.toLiveVehicle(tripsByKey[it.tripId to it.serviceDate]) },
        offlinePeriods = offlinePeriods.map { OfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
        answers = answers.map { answer ->
            VehicleAnswer(
                rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
                offered = answer.offeredVehicles.mapTo(linkedSetOf(), String::toVehicleId),
                chosen = answer.chosenVehicle?.toVehicleId(),
            )
        },
    )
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
