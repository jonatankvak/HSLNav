package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideLog
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer

/** Ride matching compares positions over at least ten seconds, so this loses nothing. */
internal const val SIGHTING_INTERVAL_MILLIS = 3_000L

/** Vehicles that were near the player this long ago without being part of a ride never will be. */
internal const val VEHICLE_RETENTION_MILLIS = 30 * 60_000L

/** Clocks of vehicles are not always right. */
private const val MAX_CLOCK_DIFFERENCE_MILLIS = 5 * 60_000L

/** Everything recorded about the **Ongoing Journey** [id]. Not thread-safe. */
internal class OngoingJourneyLog(
    val id: String,
    val startedAtEpochMillis: Long,
    finishedAtEpochMillis: Long? = null,
    fixes: List<PlayerFix> = emptyList(),
    sightings: List<LiveVehicle> = emptyList(),
    var offlinePeriods: List<OfflinePeriod> = emptyList(),
    var answers: List<VehicleAnswer> = emptyList(),
) {
    var finishedAtEpochMillis: Long? = finishedAtEpochMillis
        private set
    private val _fixes = fixes.toMutableList()
    val fixes: List<PlayerFix> get() = _fixes
    private var sightings = sightings.toMutableList()
    private val latest = sightings.associateByTo(hashMapOf(), LiveVehicle::id)

    val lastFix: PlayerFix? get() = _fixes.lastOrNull()
    val lastSightingAtMillis: Long? get() = latest.values.maxOfOrNull(LiveVehicle::positionAtEpochMillis)

    /** True while an offline period has not ended. */
    val isOffline: Boolean get() = offlinePeriods.lastOrNull()?.let { it.endedAtEpochMillis == null } == true

    fun lastSighting(id: LiveVehicleId): LiveVehicle? = latest[id]

    /** In time order. */
    fun sightingsOf(id: LiveVehicleId): List<LiveVehicle> =
        sightings.filter { it.id == id }.sortedBy(LiveVehicle::positionAtEpochMillis)

    /** False for repeated fixes, and for old ones from before the start. */
    fun addFix(fix: PlayerFix): Boolean {
        val earliest = lastFix?.atEpochMillis?.plus(1) ?: (startedAtEpochMillis - SIGHTING_INTERVAL_MILLIS)
        val isNew = finishedAtEpochMillis == null && fix.atEpochMillis >= earliest
        if (isNew) _fixes += fix
        return isNew
    }

    /** Returns the ones worth saving. */
    fun addSightings(vehicles: List<LiveVehicle>, nowMillis: Long): List<LiveVehicle> {
        val news = vehicles.filter { vehicle ->
            vehicle.isNewsAfter(latest[vehicle.id]) &&
                vehicle.positionAtEpochMillis - nowMillis <= MAX_CLOCK_DIFFERENCE_MILLIS
        }
        news.forEach { latest[it.id] = it }
        sightings += news
        return news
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

    fun finish(atMillis: Long) {
        finishedAtEpochMillis = atMillis
    }

    fun toRideLog(nowMillis: Long) = RideLog(
        fixes = _fixes.toList(),
        vehicleSightings = sightings.toList(),
        offlinePeriods = offlinePeriods,
        nowEpochMillis = nowMillis,
        isFinished = finishedAtEpochMillis != null,
    )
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
