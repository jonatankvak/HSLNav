package com.helstop.core.data.ongoing

import android.database.SQLException
import android.database.sqlite.SQLiteFullException
import android.util.Log
import com.helstop.core.data.rides.RideLog
import com.helstop.core.database.ongoing.OngoingJourneyStore
import com.helstop.core.database.ongoing.SavedOngoingJourney
import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.LiveVehicles
import com.helstop.core.model.OfflinePeriod
import com.helstop.core.model.OngoingJourneyOutcome
import com.helstop.core.model.PlayerFix
import com.helstop.core.model.VehicleAnswer
import com.helstop.core.model.VehicleTrip

/** Ride matching compares positions over at least ten seconds, so this loses nothing. */
private const val SIGHTING_INTERVAL_MILLIS = 3_000L

/** Vehicles that were near the player this long ago without being part of a ride never will be. */
private const val VEHICLE_RETENTION_MILLIS = 30 * 60_000L

/** Clocks of vehicles are not always right. */
private const val MAX_CLOCK_DIFFERENCE_MILLIS = 5 * 60_000L

/** Reconnecting faster than this leaves no gap that matters. */
private const val MIN_OFFLINE_MILLIS = 10_000L

/** A lost connection is noticed late, but no later than this. */
private const val MAX_UNNOTICED_MILLIS = 60_000L

/** How long to wait for the feed when a finished journey needs it. */
private const val CONNECT_WAIT_MILLIS = 45_000L

/** How long to look for the vehicles that a **Pending Ride** needs after reconnecting. */
private const val LOOK_AGAIN_MILLIS = 20_000L

/**
 * Everything recorded about one **Ongoing Journey**, together with its copy in the **Durable Store**.
 *
 * Locations and vehicles arrive often and wait for the next [saveSteps], which also decides when
 * **Live Vehicles** could not be seen. Everything else is saved at once. When saving fails, for example
 * because the phone is full, recording goes on in memory and each [save] tries again what is still
 * missing. Not thread-safe.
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

    /** Each vehicle as it was last seen. */
    val lastSightings: Map<LiveVehicleId, LiveVehicle> get() = latest

    /** True while **Live Vehicles** cannot be seen. A short interruption does not count. */
    val isOffline: Boolean get() = hasOpenOfflinePeriod && feed.connectedAtMillis == null

    private val lastSightingAtMillis: Long? get() = latest.values.maxOfOrNull(LiveVehicle::positionAtEpochMillis)

    /** It stays open after reconnecting until the vehicles were looked for. */
    private val hasOpenOfflinePeriod: Boolean
        get() = offlinePeriods.lastOrNull()?.let { it.endedAtEpochMillis == null } == true

    private val lastRecordedMillis: Long
        get() = maxOf(startedAtEpochMillis, lastFix?.atEpochMillis ?: 0L, lastSightingAtMillis ?: 0L)

    private var feed = FeedConnection(lastRecordedMillis, canGoOffline = finishedAtEpochMillis == null)

    /** Ignores repeated fixes, old ones from before the start, and any after the end. */
    fun addFix(fix: PlayerFix) {
        val earliest = lastFix?.atEpochMillis?.plus(1) ?: (startedAtEpochMillis - SIGHTING_INTERVAL_MILLIS)
        if (finishedAtEpochMillis != null || fix.atEpochMillis < earliest) return
        fixes += fix
        unsavedFixes += fix
    }

    /**
     * The live vehicle feed was opened again and has not connected yet. The time since the last recorded
     * step counts as offline, for example while the app was closed.
     */
    fun openFeed(nowMillis: Long) {
        feed = FeedConnection(
            unseenSinceMillis = lastRecordedMillis.coerceAtMost(nowMillis),
            canGoOffline = finishedAtEpochMillis == null,
        )
    }

    /** Keeps only the ones that add something, and none once the outcome is known. */
    fun addVehicles(vehicles: LiveVehicles, nowMillis: Long) {
        if (outcome != null) return
        val news = vehicles.vehicles.filter { vehicle ->
            vehicle.isNewsAfter(latest[vehicle.id]) &&
                vehicle.positionAtEpochMillis - nowMillis <= MAX_CLOCK_DIFFERENCE_MILLIS
        }
        news.forEach { latest[it.id] = it }
        sightings += news
        unsavedSightings += news
        feed = feed.changedTo(vehicles.isConnected, lastSightingAtMillis, nowMillis)
    }

    /**
     * Opens or closes the current offline period when it is time, and saves everything. After
     * reconnecting, the period stays open until the [awaited] vehicles were looked for.
     */
    suspend fun saveSteps(awaited: Set<LiveVehicleId>, nowMillis: Long) {
        val unseenSince = feed.unseenSinceMillis
        val connectedAt = feed.connectedAtMillis
        when {
            unseenSince == null -> Unit
            hasOpenOfflinePeriod -> if (connectedAt != null && feed.hasLookedFor(awaited, latest, nowMillis)) {
                offlinePeriods = offlinePeriods.dropLast(1) + offlinePeriods.last().endedAt(connectedAt)
                feed = feed.copy(unseenSinceMillis = null)
            }
            feed.canGoOffline && (connectedAt ?: nowMillis) - unseenSince >= MIN_OFFLINE_MILLIS ->
                offlinePeriods += OfflinePeriod(startedAtEpochMillis = unseenSince, endedAtEpochMillis = null)
            connectedAt != null -> feed = feed.copy(unseenSinceMillis = null)
        }
        save()
    }

    /** False once the [awaited] vehicles were looked for, or after waiting long enough for the feed. */
    fun isWaitingFor(awaited: Set<LiveVehicleId>, waitedMillis: Long, nowMillis: Long): Boolean {
        val lookMillis = if (feed.connectedAtMillis == null) 0L else LOOK_AGAIN_MILLIS
        return waitedMillis < CONNECT_WAIT_MILLIS + lookMillis && !feed.hasLookedFor(awaited, latest, nowMillis)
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

    suspend fun addAnswer(answer: VehicleAnswer) {
        answers += answer
        save()
    }

    /**
     * Records when the journey was finished. The [outcome] follows once its **Rides** are matched, and then
     * the saved vehicles are deleted, because nothing needs them any more.
     */
    suspend fun finish(atMillis: Long, outcome: OngoingJourneyOutcome? = null) {
        finishedAtEpochMillis = atMillis
        this.outcome = outcome
        if (outcome != null) unsavedSightings.clear()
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
        /** Null when there is none, or when it cannot be read. */
        suspend fun load(store: OngoingJourneyStore): OngoingJourneyRecord? = try {
            store.load()?.let { OngoingJourneyRecord(store, it) }
        } catch (failure: SQLException) {
            Log.e("OngoingJourney", "The saved journey cannot be read", failure)
            null
        }

        /** Fails when it cannot be saved, because then it would be lost with the app. */
        suspend fun create(
            store: OngoingJourneyStore,
            id: String,
            startedAtEpochMillis: Long,
        ): Result<OngoingJourneyRecord> = try {
            store.create(id, startedAtEpochMillis)
            Result.success(OngoingJourneyRecord(store, SavedOngoingJourney(id, startedAtEpochMillis)))
        } catch (failure: SQLiteFullException) {
            Result.failure(PhoneFullException(failure))
        } catch (failure: SQLException) {
            Result.failure(failure)
        }
    }
}

/**
 * What the live vehicle feed has shown since it was opened.
 *
 * @property unseenSinceMillis when vehicles were last seen, or null while they are being seen.
 * @property canGoOffline false when the journey was already finished. Nothing is recorded any more then,
 * so only an offline period that is still open matters.
 */
private data class FeedConnection(
    val unseenSinceMillis: Long?,
    val canGoOffline: Boolean,
    val connectedAtMillis: Long? = null,
) {
    fun changedTo(isConnected: Boolean, lastSightingAtMillis: Long?, nowMillis: Long): FeedConnection = when {
        isConnected == (connectedAtMillis != null) -> this
        isConnected -> copy(connectedAtMillis = nowMillis)
        else -> copy(
            connectedAtMillis = null,
            unseenSinceMillis = unseenSinceMillis
                ?: (lastSightingAtMillis ?: nowMillis).coerceIn(nowMillis - MAX_UNNOTICED_MILLIS, nowMillis),
        )
    }

    /** True once every vehicle in [awaited] was seen after connecting, or enough time has passed since. */
    fun hasLookedFor(
        awaited: Set<LiveVehicleId>,
        lastSightings: Map<LiveVehicleId, LiveVehicle>,
        nowMillis: Long,
    ): Boolean {
        val connectedAt = connectedAtMillis ?: return false
        return nowMillis - connectedAt >= LOOK_AGAIN_MILLIS ||
            awaited.all { id ->
                val seen = lastSightings[id]
                seen?.trip != null && seen.positionAtEpochMillis >= connectedAt
            }
    }
}

private fun OfflinePeriod.endedAt(atMillis: Long) = copy(endedAtEpochMillis = maxOf(atMillis, startedAtEpochMillis))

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
