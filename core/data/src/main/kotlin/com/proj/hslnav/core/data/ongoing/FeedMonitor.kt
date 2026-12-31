package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OfflinePeriod

/** Reconnecting faster than this leaves no gap that matters. */
private const val MIN_OFFLINE_MILLIS = 10_000L

/** A lost connection is noticed late, but no later than this. */
private const val MAX_UNNOTICED_MILLIS = 60_000L

/** How long to wait for the feed when a finished journey needs it. */
private const val CONNECT_WAIT_MILLIS = 45_000L

/** How long to look for the vehicles that a **Pending Ride** needs after reconnecting. */
private const val LOOK_AGAIN_MILLIS = 20_000L

/**
 * Tells from the live vehicle feed when **Live Vehicles** could not be seen. It only reads [record].
 * Not thread-safe.
 */
internal class FeedMonitor(private val record: OngoingJourneyRecord, nowMillis: Long) {
    /** After the end nothing is recorded any more, so only a period that is still open matters. */
    private val canGoOffline = record.finishedAtEpochMillis == null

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
                    ?: (record.lastSightingAtMillis ?: nowMillis)
                        .coerceIn(nowMillis - MAX_UNNOTICED_MILLIS, nowMillis)
            }
        }
    }

    /**
     * The offline periods of the record, with the current one opened or closed when it is time. After
     * reconnecting, it stays open until every vehicle in [awaited] was seen or enough time has passed.
     * Always give the result back to the record, because a change is returned only once.
     */
    fun updatedOfflinePeriods(awaited: Set<LiveVehicleId>, nowMillis: Long): List<OfflinePeriod> {
        val periods = record.offlinePeriods
        val unseenSince = unseenSinceMillis ?: return periods
        val connectedAt = connectedAtMillis
        return when {
            record.isOffline -> if (connectedAt != null && hasLookedAgain(awaited, connectedAt, nowMillis)) {
                unseenSinceMillis = null
                periods.dropLast(1) + periods.last().endedAt(connectedAt)
            } else {
                periods
            }
            canGoOffline && (connectedAt ?: nowMillis) - unseenSince >= MIN_OFFLINE_MILLIS ->
                periods + OfflinePeriod(startedAtEpochMillis = unseenSince, endedAtEpochMillis = null)
            else -> {
                if (connectedAt != null) unseenSinceMillis = null
                periods
            }
        }
    }

    /** False once every vehicle in [awaited] was seen again, or after waiting long enough for the feed. */
    fun isWaitingFor(awaited: Set<LiveVehicleId>, waitedMillis: Long, nowMillis: Long): Boolean {
        val connectedAt = connectedAtMillis ?: return waitedMillis < CONNECT_WAIT_MILLIS
        return waitedMillis < CONNECT_WAIT_MILLIS + LOOK_AGAIN_MILLIS &&
            !hasLookedAgain(awaited, connectedAt, nowMillis)
    }

    private fun hasLookedAgain(awaited: Set<LiveVehicleId>, connectedAt: Long, nowMillis: Long): Boolean =
        nowMillis - connectedAt >= LOOK_AGAIN_MILLIS ||
            awaited.all { id ->
                val seen = record.lastSighting(id)
                seen?.trip != null && seen.positionAtEpochMillis >= connectedAt
            }

    /** After a restart, the time the app was closed counts as offline. */
    private fun lastRecordedMillis(): Long = maxOf(
        record.startedAtEpochMillis,
        record.lastFix?.atEpochMillis ?: 0L,
        record.lastSightingAtMillis ?: 0L,
    )
}

private fun OfflinePeriod.endedAt(atMillis: Long) = copy(endedAtEpochMillis = maxOf(atMillis, startedAtEpochMillis))
