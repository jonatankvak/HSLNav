package com.proj.hslnav.core.data.rides

import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus

/**
 * Finds the **Rides** in an **Ongoing Journey** by comparing where the player was with where the
 * vehicles were, following the rules in `docs/adr/0004-ride-based-journeys.md`.
 *
 * It keeps no state: the same log always gives the same answer, so it can be run again whenever a
 * new location arrives, after a restart, or once an offline phone is back online.
 *
 * Fixes marked as fake never count. Debug builds can still test with fake locations, because
 * `:core:location` lets them through there without a mark.
 */
class RideMatcher {
    fun match(log: RideLog): RideMatches {
        val (fakeFixes, realFixes) = log.fixes
            .filter { isUsableForMatching(it.accuracyMeters) }
            .sortedBy(PlayerFix::atEpochMillis)
            .partition(PlayerFix::isFake)
            .let { (fake, real) -> fake.oneForEachTime() to real.oneForEachTime() }
        val tracks = log.vehicleSightings.toTracks()
        val finders = tracks
            .map { track -> track.vehicle.id to RideCandidateFinder(track, realFixes, log) }
        fun hasLeft(candidate: RideCandidate.Accepted) = candidate.onwardNeed == null ||
            finders.any { (_, finder) -> finder.tookPlayerOn(candidate.onwardNeed, after = candidate.ride) }
        val candidates = finders.flatMap { (_, finder) -> finder.find() }.flatMap { candidate ->
            val isLost = candidate is RideCandidate.Accepted &&
                candidate.otherwise.isNotEmpty() &&
                candidate.onwardNeed?.isTooEarlyToTell != true &&
                !hasLeft(candidate)
            if (isLost) candidate.otherwise else listOf(candidate)
        }
        val (left, notContinued) = candidates.filterIsInstance<RideCandidate.Accepted>().partition(::hasLeft)
        val (undecided, notLeft) = notContinued.partition { it.onwardNeed?.isTooEarlyToTell == true }
        val accepted = left + undecided.map { it.copy(status = RideStatus.ONGOING) }
        val unsettled = candidates.filterIsInstance<RideCandidate.Unsettled>()
        val onVehicles = (accepted + unsettled).map(RideCandidate::window)
        val rejectedVehicles = candidates.filterIsInstance<RideCandidate.Rejected>()
            .map(RideCandidate.Rejected::ride)
            .plus(notLeft.map(RideCandidate.Accepted::notLeftAtStop))
            .filter { rejected -> onVehicles.none { it.overlapsMostOf(rejected.window()) } }
            .longestOfEachOverlap()
        val unmatched = realFixes.splitAround(onVehicles)
            .flatMap(List<PlayerFix>::fastTravel)
            .filter(log::isSettled)
            .map { it.rejected(log.reasonForNoVehicle(it)) }
            // Driving on after leaving a vehicle's side is part of the travel already rejected.
            .filter { travel -> rejectedVehicles.none { it.window().overlaps(travel.window()) } }
        val fakeTravel = fakeFixes.fastTravel()
        val fake = fakeTravel.map { it.rejected(RideRejectionReason.FAKE_LOCATION) }
        val rides = accepted.toMatchedRides()

        return RideMatches(
            rides = rides,
            rejected = (rejectedVehicles + unmatched + fake).sortedBy(RejectedRide::startedAtEpochMillis),
            vehiclesToFollow = finders
                .filter { (_, finder) -> finder.isWorthFollowing() }
                .mapTo(linkedSetOf()) { (id, _) -> id },
            ongoingVehicles = rides.ongoingVehicles(tracks, realFixes),
            lastFastTravelAtEpochMillis = (realFixes.fastTravel() + fakeTravel).maxOfOrNull(FastTravel::endMillis),
        )
    }
}

private fun List<PlayerFix>.oneForEachTime(): List<PlayerFix> = distinctBy(PlayerFix::atEpochMillis)

/** False while a vehicle can still turn up that explains the travel. */
private fun RideLog.isSettled(travel: FastTravel): Boolean {
    val isOver = nowEpochMillis - travel.endMillis > RideLimits.ONGOING_TIMEOUT_MILLIS
    return isFinished || (isOver && !isOfflineNow)
}

private fun RideLog.reasonForNoVehicle(travel: FastTravel): RideRejectionReason {
    val offlineMillis = offlinePeriods.sumOf { period ->
        val end = minOf(period.endedAtEpochMillis ?: nowEpochMillis, travel.endMillis)
        (end - maxOf(period.startedAtEpochMillis, travel.startMillis)).coerceAtLeast(0L)
    }
    return if (offlineMillis * 2 >= travel.endMillis - travel.startMillis) {
        RideRejectionReason.NEVER_MATCHED_ONLINE
    } else {
        RideRejectionReason.NO_MATCHING_VEHICLE
    }
}

private fun RideCandidate.Accepted.notLeftAtStop() =
    RejectedRide(ride.vehicle, RideRejectionReason.NOT_LEFT_AT_STOP, window.first, window.last)

private fun FastTravel.rejected(reason: RideRejectionReason) =
    RejectedRide(vehicle = null, reason = reason, startedAtEpochMillis = startMillis, endedAtEpochMillis = endMillis)

private fun RejectedRide.window(): LongRange = startedAtEpochMillis..endedAtEpochMillis

/** The fixes before, between and after the [windows]. */
private fun List<PlayerFix>.splitAround(windows: List<LongRange>): List<List<PlayerFix>> =
    filter { fix -> windows.none { fix.atEpochMillis in it } }
        .groupBy { fix -> windows.count { it.last < fix.atEpochMillis } }
        .values
        .toList()

private fun List<RejectedRide>.longestOfEachOverlap(): List<RejectedRide> {
    val kept = mutableListOf<RejectedRide>()
    sortedByDescending { it.endedAtEpochMillis - it.startedAtEpochMillis }.forEach { travel ->
        if (kept.none { it.window().overlapsMostOf(travel.window()) }) kept += travel
    }
    return kept
}

private fun LongRange.overlaps(other: LongRange): Boolean = first <= other.last && other.first <= last

private fun LongRange.overlapsMostOf(other: LongRange): Boolean {
    val shared = minOf(last, other.last) - maxOf(first, other.first)
    return shared * 2 >= other.last - other.first
}
