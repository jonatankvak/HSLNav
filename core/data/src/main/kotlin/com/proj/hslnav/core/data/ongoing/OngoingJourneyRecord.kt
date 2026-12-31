package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehicleTrip

/** Ride matching compares positions over at least ten seconds, so this loses nothing. */
private const val SIGHTING_INTERVAL_MILLIS = 3_000L

/** Vehicles that were near the player this long ago without being part of a ride never will be. */
private const val VEHICLE_RETENTION_MILLIS = 30 * 60_000L

/** Clocks of vehicles are not always right. */
private const val MAX_CLOCK_DIFFERENCE_MILLIS = 5 * 60_000L

/**
 * Everything recorded about one **Ongoing Journey**, together with its copy in the **Durable Store**.
 *
 * Locations, vehicles and offline periods arrive often and wait for the next [save]. Everything else is
 * saved at once. When saving fails, for example because the phone is full, recording goes on in memory
 * and each [save] tries again what is still missing. Not thread-safe.
 */
internal class OngoingJourneyRecord private constructor(
    private val store: OngoingJourneyStore,
    saved: SavedOngoingJourney,
) {
    val id: String = saved.id
    val startedAtEpochMillis: Long = saved.startedAtEpochMillis
    var finishedAtEpochMillis: Long? = saved.finishedAtEpochMillis
        private set
    var outcome: OngoingJourneyOutcome? = saved.outcome
        private set
    var offlinePeriods: List<OfflinePeriod> = saved.offlinePeriods
        private set
    var answers: List<VehicleAnswer> = saved.answers
        private set
    private val fixes = saved.fixes.toMutableList()
    private var sightings = saved.sightings.toMutableList()
    private val latest = saved.sightings.associateByTo(hashMapOf(), LiveVehicle::id)

    private val unsavedFixes = mutableListOf<PlayerFix>()
    private val unsavedSightings = mutableListOf<LiveVehicle>()
    private val savedTrips = saved.sightings.mapNotNullTo(hashSetOf()) { it.trip?.key }
    private var savedOfflinePeriods = saved.offlinePeriods
    private var savedAnswerCount = saved.answers.size
    private var savedEnd = saved.finishedAtEpochMillis to saved.outcome

    val lastFix: PlayerFix? get() = fixes.lastOrNull()
    val lastSightingAtMillis: Long? get() = latest.values.maxOfOrNull(LiveVehicle::positionAtEpochMillis)

    /** True while an offline period has not ended. */
    val isOffline: Boolean get() = offlinePeriods.lastOrNull()?.let { it.endedAtEpochMillis == null } == true

    fun lastSighting(id: LiveVehicleId): LiveVehicle? = latest[id]

    /** Ignores repeated fixes, old ones from before the start, and any after the end. */
    fun addFix(fix: PlayerFix) {
        val earliest = lastFix?.atEpochMillis?.plus(1) ?: (startedAtEpochMillis - SIGHTING_INTERVAL_MILLIS)
        if (finishedAtEpochMillis != null || fix.atEpochMillis < earliest) return
        fixes += fix
        unsavedFixes += fix
    }

    /** Keeps only the ones that add something, and none once the outcome is known. */
    fun addSightings(vehicles: List<LiveVehicle>, nowMillis: Long) {
        if (outcome != null) return
        val news = vehicles.filter { vehicle ->
            vehicle.isNewsAfter(latest[vehicle.id]) &&
                vehicle.positionAtEpochMillis - nowMillis <= MAX_CLOCK_DIFFERENCE_MILLIS
        }
        news.forEach { latest[it.id] = it }
        sightings += news
        unsavedSightings += news
    }

    /** Keeps memory use steady on long journeys. The saved copy keeps everything. */
    fun forgetVehicles(needed: Set<LiveVehicleId>, nowMillis: Long) {
        val outdated = latest.values
            .filter { it.id !in needed && nowMillis - it.positionAtEpochMillis > VEHICLE_RETENTION_MILLIS }
            .mapTo(hashSetOf(), LiveVehicle::id)
        if (outdated.isEmpty()) return
        latest.keys -= outdated
        sightings = sightings.filterTo(mutableListOf()) { it.id !in outdated }
    }

    fun replaceOfflinePeriods(periods: List<OfflinePeriod>) {
        offlinePeriods = periods
    }

    suspend fun addAnswer(answer: VehicleAnswer) {
        answers += answer
        save()
    }

    suspend fun finish(atMillis: Long) {
        finishedAtEpochMillis = atMillis
        save()
    }

    /** Also deletes the saved vehicles, because they are not needed after matching. */
    suspend fun end(outcome: OngoingJourneyOutcome) {
        this.outcome = outcome
        unsavedSightings.clear()
        save()
    }

    /** Saves whatever is not in the **Durable Store** yet. */
    suspend fun save() {
        if (unsavedFixes.isNotEmpty() || unsavedSightings.isNotEmpty()) {
            val trips = unsavedSightings.mapNotNull(LiveVehicle::trip).distinctBy { it.key }
                .filter { it.key !in savedTrips }
            trySaving {
                store.append(id, unsavedFixes.toList(), unsavedSightings.toList(), trips)
                unsavedFixes.clear()
                unsavedSightings.clear()
                trips.mapTo(savedTrips) { it.key }
            }
        }
        if (offlinePeriods != savedOfflinePeriods) {
            trySaving {
                store.replaceOfflinePeriods(id, offlinePeriods)
                savedOfflinePeriods = offlinePeriods
            }
        }
        trySaving {
            answers.drop(savedAnswerCount).forEach {
                store.addAnswer(id, it)
                savedAnswerCount += 1
            }
        }
        val end = finishedAtEpochMillis to outcome
        if (end != savedEnd) {
            trySaving {
                store.update(id, finishedAtEpochMillis, outcome)
                if (outcome != null) store.deleteVehicles(id)
                savedEnd = end
            }
        }
    }

    /** Returns false when that failed. */
    suspend fun delete(): Boolean = trySaving { store.delete(id) }

    fun toRideLog(nowMillis: Long) = RideLog(
        fixes = fixes.toList(),
        vehicleSightings = sightings.toList(),
        offlinePeriods = offlinePeriods,
        nowEpochMillis = nowMillis,
        isFinished = finishedAtEpochMillis != null,
    )

    companion object {
        /** Null when there is none. */
        suspend fun load(store: OngoingJourneyStore): OngoingJourneyRecord? =
            store.load()?.let { OngoingJourneyRecord(store, it) }

        /** Fails when it cannot be saved, because then it would be lost with the app. */
        suspend fun create(store: OngoingJourneyStore, id: String, startedAtEpochMillis: Long): OngoingJourneyRecord {
            store.create(id, startedAtEpochMillis)
            return OngoingJourneyRecord(store, SavedOngoingJourney(id, startedAtEpochMillis))
        }
    }
}

private val VehicleTrip.key get() = id to serviceDate

private inline fun trySaving(block: () -> Unit): Boolean = try {
    block()
    true
} catch (_: SQLException) {
    // Memory still has everything, and the next save tries again.
    false
}

/** Stops and trips always matter. Positions in between only now and then. */
private fun LiveVehicle.isNewsAfter(previous: LiveVehicle?): Boolean = when {
    previous == null -> true
    positionAtEpochMillis <= previous.positionAtEpochMillis -> false
    positionAtEpochMillis - previous.positionAtEpochMillis >= SIGHTING_INTERVAL_MILLIS -> true
    else ->
        currentStopId != previous.currentStopId ||
            nextStopId != previous.nextStopId ||
            trip?.id != previous.trip?.id
}
