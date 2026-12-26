package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.OfflinePeriod
import com.proj.hslnav.core.model.LiveVehicleId

/** Reconnecting faster than this leaves no gap that matters. */
internal const val MIN_OFFLINE_MILLIS = 10_000L

/** A lost connection is noticed late, but no later than this. */
private const val MAX_UNNOTICED_MILLIS = 60_000L

/** How long to look for the vehicles that a **Pending Ride** needs after reconnecting. */
internal const val LOOK_AGAIN_MILLIS = 20_000L

/** Turns the state of the live vehicle feed into the offline periods of [log]. Not thread-safe. */
internal class FeedMonitor(private val log: OngoingJourneyLog, nowMillis: Long) {
    /** When vehicles were last seen, or null while they are being seen. */
    private var unseenSinceMillis: Long? = lastRecordedMillis().coerceAtMost(nowMillis)
    private var connectedAtMillis: Long? = null

    val isConnected: Boolean get() = connectedAtMillis != null

    fun onConnection(isConnected: Boolean, nowMillis: Long) {
        when {
            isConnected == this.isConnected -> Unit
            isConnected -> connectedAtMillis = nowMillis
            else -> {
                connectedAtMillis = null
                unseenSinceMillis = unseenSinceMillis
                    ?: (log.lastSightingAtMillis ?: nowMillis).coerceIn(nowMillis - MAX_UNNOTICED_MILLIS, nowMillis)
            }
        }
    }

    /**
     * Opens or closes the current offline period and returns true when it did. After reconnecting,
     * the period stays open until every vehicle in [awaited] was seen or enough time has passed.
     */
    fun update(awaited: Set<LiveVehicleId>, nowMillis: Long): Boolean {
        val unseenSince = unseenSinceMillis ?: return false
        val connectedAt = connectedAtMillis
        val isOpen = log.isOffline
        return when {
            connectedAt == null -> !isOpen && nowMillis - unseenSince >= MIN_OFFLINE_MILLIS && open(unseenSince)
            !isOpen && connectedAt - unseenSince >= MIN_OFFLINE_MILLIS -> open(unseenSince)
            !isOpen -> false.also { unseenSinceMillis = null }
            hasLookedAgain(awaited, connectedAt, nowMillis) -> close(connectedAt)
            else -> false
        }
    }

    fun hasLookedAgain(awaited: Set<LiveVehicleId>, nowMillis: Long): Boolean =
        connectedAtMillis?.let { hasLookedAgain(awaited, it, nowMillis) } == true

    private fun hasLookedAgain(awaited: Set<LiveVehicleId>, connectedAt: Long, nowMillis: Long): Boolean =
        nowMillis - connectedAt >= LOOK_AGAIN_MILLIS ||
            awaited.all { id ->
                val seen = log.lastSighting(id)
                seen?.trip != null && seen.positionAtEpochMillis >= connectedAt
            }

    private fun open(atMillis: Long): Boolean {
        log.offlinePeriods += OfflinePeriod(startedAtEpochMillis = atMillis, endedAtEpochMillis = null)
        return true
    }

    private fun close(atMillis: Long): Boolean {
        val last = log.offlinePeriods.last()
        log.offlinePeriods = log.offlinePeriods.dropLast(1) +
            last.copy(endedAtEpochMillis = maxOf(atMillis, last.startedAtEpochMillis))
        unseenSinceMillis = null
        return true
    }

    /** After a restart, the time the app was closed counts as offline. */
    private fun lastRecordedMillis(): Long = maxOf(
        log.startedAtEpochMillis,
        log.lastFix?.atEpochMillis ?: 0L,
        log.lastSightingAtMillis ?: 0L,
    )
}
