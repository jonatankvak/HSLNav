package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import android.util.Log
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer
import java.time.LocalDate
import javax.inject.Inject

internal data class LoadedOngoingJourney(val log: OngoingJourneyLog, val outcome: OngoingJourneyOutcome?)

/**
 * Saves the **Ongoing Journey** in small steps. When saving fails, for example because the phone is
 * full, tracking goes on in memory. Locations, vehicles and offline periods are tried again with the
 * next step. Not thread-safe.
 */
internal class OngoingJourneySaver @Inject constructor(private val store: OngoingJourneyStore) {
    private val unsavedFixes = mutableListOf<PlayerFix>()
    private val unsavedSightings = mutableListOf<LiveVehicle>()
    private val savedTrips = hashSetOf<Pair<String, LocalDate>>()
    private var savedOfflinePeriods = emptyList<OfflinePeriod>()

    suspend fun load(): LoadedOngoingJourney? = try {
        store.load()?.let { LoadedOngoingJourney(it.toLog(), it.outcome) }
    } catch (failure: SQLException) {
        Log.e("OngoingJourney", "The saved journey cannot be read", failure)
        null
    }

    suspend fun create(log: OngoingJourneyLog) {
        store.create(log.id, log.startedAtEpochMillis)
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
            store.append(journeyId, unsavedFixes.toList(), unsavedSightings.toList(), trips)
            unsavedFixes.clear()
            unsavedSightings.clear()
            trips.mapTo(savedTrips) { it.id to it.serviceDate }
        }
    }

    suspend fun saveOfflinePeriods(log: OngoingJourneyLog): Boolean {
        val periods = log.offlinePeriods
        if (periods == savedOfflinePeriods) return true
        return trySaving {
            store.replaceOfflinePeriods(log.id, periods)
            savedOfflinePeriods = periods
        }
    }

    suspend fun saveAnswer(journeyId: String, answer: VehicleAnswer): Boolean =
        trySaving { store.addAnswer(journeyId, answer) }

    suspend fun saveInfo(log: OngoingJourneyLog, outcome: OngoingJourneyOutcome?): Boolean = trySaving {
        store.update(log.id, log.finishedAtEpochMillis, outcome)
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

private fun SavedOngoingJourney.toLog() = OngoingJourneyLog(
    id = id,
    startedAtEpochMillis = startedAtEpochMillis,
    finishedAtEpochMillis = finishedAtEpochMillis,
    fixes = fixes,
    sightings = sightings,
    offlinePeriods = offlinePeriods,
    answers = answers,
)
