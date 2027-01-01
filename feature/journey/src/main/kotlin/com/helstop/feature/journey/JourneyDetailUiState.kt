package com.helstop.feature.journey

import com.helstop.core.maps.JourneyMapData
import com.helstop.core.maps.toMapData
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop

sealed interface JourneyDetailUiState {
    data object Loading : JourneyDetailUiState

    data object Error : JourneyDetailUiState

    /**
     * @property rewards add up to [xpEarned]. Empty when new stops are the only reward, because the rest
     * of the screen already says it.
     * @property sections the whole journey from the first **Stop** to the last.
     */
    data class Content(
        val title: String,
        val isSimulated: Boolean,
        val startedAtEpochMillis: Long,
        val finishedAtEpochMillis: Long,
        val xpEarned: Int,
        val rewards: List<JourneyRewardLine>,
        val sections: List<JourneyDetailSection>,
        val map: JourneyMapData,
    ) : JourneyDetailUiState
}

/**
 * One ride with every **Stop** on it.
 *
 * @property ride null for a **Journey** without saved rides, which is one section.
 * @property changeMillis how long the change from the ride before took. Null for the first ride.
 */
data class JourneyDetailSection(
    val ride: JourneyRideLabel?,
    val changeMillis: Long?,
    val stops: List<JourneyDetailStop>,
)

/** @property isNew only for the visit that made the **Discovery**, not for later ones in the same journey. */
data class JourneyDetailStop(
    val name: String,
    val visitedAtEpochMillis: Long,
    val isNew: Boolean,
)

internal fun JourneyHistoryEntry.toDetail() = JourneyDetailUiState.Content(
    title = journey.title,
    isSimulated = journey.source == JourneySource.SIMULATED,
    startedAtEpochMillis = journey.startedAtEpochMillis,
    finishedAtEpochMillis = journey.finishedAtEpochMillis,
    xpEarned = xpEarned,
    rewards = rewards.toLines().takeIf { it.size > 1 || rewards.newLocationIds.isEmpty() }.orEmpty(),
    sections = journey.toSections(rewards.newLocationIds),
    map = journey.toMapData(newlyDiscoveredIds = rewards.newLocationIds),
)

private fun Journey.toSections(newLocationIds: Set<String>): List<JourneyDetailSection> {
    val unseenNewIds = newLocationIds.toMutableSet()
    fun JourneyVisitedStop.toDetailStop(visitedAtEpochMillis: Long = this.visitedAtEpochMillis) = JourneyDetailStop(
        name = toTransitLocation().name,
        visitedAtEpochMillis = visitedAtEpochMillis,
        isNew = unseenNewIds.remove(transitLocationId),
    )

    val stopRanges = rideStopRanges()
        ?: return listOf(JourneyDetailSection(null, null, visitedStops.map { it.toDetailStop() }))
    return rides.mapIndexed { index, ride ->
        JourneyDetailSection(
            ride = ride.toLabel(),
            changeMillis = rides.getOrNull(index - 1)?.let { ride.boardedAtEpochMillis - it.exitedAtEpochMillis },
            stops = stopRanges[index].map { stopIndex ->
                val stop = visitedStops[stopIndex]
                // A change at one Stop is saved as one visit, with the time of the exit.
                if (stopIndex == stopRanges[index].first) {
                    stop.toDetailStop(ride.boardedAtEpochMillis)
                } else {
                    stop.toDetailStop()
                }
            },
        )
    }
}

/**
 * Which of the [Journey.visitedStops] belong to each ride. Two rides share a **Stop** when the player
 * changed there. Null when there are no rides, or when they do not cover every stop, because no stop
 * may go missing.
 */
private fun Journey.rideStopRanges(): List<IntRange>? {
    var previousExit = -1
    val ranges = rides.map { ride ->
        val boarding = visitedStops.indexOfFrom(previousExit) { it.stopId == ride.boardingStopId }
        // A ride can pass its exit stop earlier or the journey can return to it later, so the time decides.
        // Only a visit that was merged with the one before has another time, and then it is the first match.
        val exit = visitedStops.indexOfFrom(boarding) {
            it.stopId == ride.exitStopId && it.visitedAtEpochMillis == ride.exitedAtEpochMillis
        }.takeIf { it >= 0 } ?: visitedStops.indexOfFrom(boarding) { it.stopId == ride.exitStopId }
        if (boarding < 0 || exit < 0 || boarding > previousExit + 1) return null
        previousExit = exit
        boarding..exit
    }
    return ranges.takeIf { it.isNotEmpty() && previousExit == visitedStops.lastIndex }
}

private inline fun <T> List<T>.indexOfFrom(start: Int, predicate: (T) -> Boolean): Int {
    for (index in start.coerceAtLeast(0)..lastIndex) if (predicate(this[index])) return index
    return -1
}
