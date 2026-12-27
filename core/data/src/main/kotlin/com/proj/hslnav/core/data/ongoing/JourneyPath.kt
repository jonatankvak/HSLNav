package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.PlayerFix
import com.proj.hslnav.core.data.rides.RideLimits
import com.proj.hslnav.core.data.rides.VehicleTrack
import com.proj.hslnav.core.data.rides.accuracyAllowance
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.distanceMetersTo

/** Less accurate locations would draw a path the player never took. */
private const val MAX_PATH_ACCURACY_METERS = 50f

/** In tunnels, less accurate locations cannot show that the player left the vehicle. */
private const val MAX_EXIT_ACCURACY_METERS = 30f

/** One stray location must not take the player off the vehicle. */
private const val LOCATIONS_TO_LEAVE = 2

/** Smaller moves are noise while standing still. */
private const val MIN_PATH_STEP_METERS = 10f

private const val VEHICLE_ACCURACY_METERS = 10f

/** While a vehicle is not reported for longer than this, the player's own locations are used. */
private const val MAX_VEHICLE_SILENCE_MILLIS = 60_000L

/** The vehicle's reports can be this much behind the phone's locations. */
private const val VEHICLE_DELAY_MILLIS = 15_000L

/** Moving this much away from a **Stop** means that the vehicle was already there. */
private const val PASSED_STOP_METERS = 50

/**
 * The way the player went. On a **Ride** it follows the vehicle, because phones jump between
 * stations in tunnels. Everywhere else it follows the player's own locations.
 */
internal fun OngoingJourneyLog.toPath(
    rides: List<MatchedRide>,
    untilMillis: Long = finishedAtEpochMillis ?: Long.MAX_VALUE,
): List<JourneyPathPoint> {
    val ridePaths = rides.map { RidePath(vehiclePath(it, untilMillis), it.onBoardUntilMillis()) }
    val onVehicles = ridePaths.flatMap(RidePath::stretches)
    val onOwn = fixes
        .filter { fix ->
            fix.atEpochMillis <= untilMillis &&
                fix.accuracyMeters <= MAX_PATH_ACCURACY_METERS &&
                onVehicles.none { fix.atEpochMillis in it.window } &&
                ridePaths.none { it.hasPassed(fix) }
        }
        .map { PathStep(it.position, it.atEpochMillis, it.accuracyMeters) }
    return (onOwn + onVehicles.flatMap(VehiclePath::steps))
        .sortedBy(PathStep::atEpochMillis)
        .withoutStrayPlaces()
        .withoutNoise()
        .map { JourneyPathPoint(it.position, it.atEpochMillis) }
}

/**
 * A stretch in which the vehicle was reported without long breaks.
 *
 * @property window when the player's own locations are not used.
 */
private class VehiclePath(steps: List<PathStep>, leftAtMillis: Long?) {
    val steps = steps.map { it.copy(isCertain = true) }
    val window: LongRange = steps.first().atEpochMillis - VEHICLE_DELAY_MILLIS..minOf(
        steps.last().atEpochMillis + VEHICLE_DELAY_MILLIS,
        leftAtMillis ?: Long.MAX_VALUE,
    )
}

/** The [stretches] of one **Ride**, with silences of the vehicle between them. */
private class RidePath(val stretches: List<VehiclePath>, private val onBoardUntilMillis: Long) {
    /** During a silence, the phone can keep reporting a station that the vehicle already left. */
    fun hasPassed(fix: PlayerFix): Boolean {
        val before = stretches.takeWhile { it.window.last < fix.atEpochMillis }
        if (before.isEmpty() || fix.atEpochMillis >= onBoardUntilMillis) return false
        val metersToLast = before.last().steps.last().position.distanceMetersTo(fix.position)
        return before.any { stretch ->
            stretch.steps.any { it.position.distanceMetersTo(fix.position) + fix.accuracyMeters < metersToLast }
        }
    }
}

private fun MatchedRide.onBoardUntilMillis(): Long =
    if (status == RideStatus.ONGOING) Long.MAX_VALUE else options.maxOf { it.exitStop.visitedAtEpochMillis }

/** Empty while it is not certain which vehicle it was. */
private fun OngoingJourneyLog.vehiclePath(ride: MatchedRide, untilMillis: Long): List<VehiclePath> {
    val option = ride.options.singleOrNull()
    val sightings = option?.vehicle?.id?.let(::sightingsOf)
    if (option == null || sightings.isNullOrEmpty()) return emptyList()
    val boardedAt = option.boardingStop.visitedAtEpochMillis
    val isOngoing = ride.status == RideStatus.ONGOING
    val leftAt = if (isOngoing) leftVehicleAtMillis(sightings, boardedAt) else null
    val end = if (isOngoing) leftAt ?: Long.MAX_VALUE else option.exitStop.visitedAtEpochMillis
    return sightings
        .filter { it.positionAtEpochMillis in boardedAt..minOf(end, untilMillis) }
        .map { PathStep(it.position, it.positionAtEpochMillis, VEHICLE_ACCURACY_METERS) }
        .withoutStrayPlaces()
        .fromStop(option.boardingStop.stop.location.position)
        .let { if (isOngoing) it else it.untilStop(option.exitStop.stop.location.position) }
        .splitAtSilences()
        .map { VehiclePath(it, leftAt) }
}

/**
 * When the player was last with the vehicle, or null while they still are. The **Ride** itself goes
 * on until the exit is certain, but meanwhile the path must not drive off with the vehicle.
 */
private fun OngoingJourneyLog.leftVehicleAtMillis(sightings: List<LiveVehicle>, boardedAtMillis: Long): Long? {
    val track = VehicleTrack(sightings, trip = null)
    val accurate = fixes.filter {
        it.atEpochMillis >= boardedAtMillis &&
            it.accuracyMeters <= MAX_EXIT_ACCURACY_METERS &&
            track.positionAt(it.atEpochMillis) != null
    }
    val together = accurate.indexOfLast { fix ->
        val meters = track.positionAt(fix.atEpochMillis)?.distanceMetersTo(fix.position) ?: 0
        meters <= RideLimits.togetherMeters(track.vehicle.mode) + fix.accuracyAllowance()
    }
    val hasLeft = accurate.lastIndex - together >= LOCATIONS_TO_LEAVE
    return if (hasLeft) accurate.getOrNull(together)?.atEpochMillis ?: boardedAtMillis else null
}

/** The time of boarding is not exact, so the vehicle can still be on its way to the **Stop**. */
private fun List<PathStep>.fromStop(stop: GeoPoint): List<PathStep> {
    var nearest = 0
    var nearestMeters = Int.MAX_VALUE
    for ((index, step) in withIndex()) {
        val meters = step.position.distanceMetersTo(stop)
        if (meters < nearestMeters) {
            nearest = index
            nearestMeters = meters
        }
        if (meters > nearestMeters + PASSED_STOP_METERS) break
    }
    return drop(nearest)
}

/** The time of getting off is not exact either, so the vehicle can already have left. */
private fun List<PathStep>.untilStop(stop: GeoPoint): List<PathStep> = asReversed().fromStop(stop).asReversed()

private fun List<PathStep>.splitAtSilences(): List<List<PathStep>> {
    val stretches = mutableListOf<MutableList<PathStep>>()
    forEach { step ->
        val current = stretches.lastOrNull()
        val silence = current?.let { step.atEpochMillis - it.last().atEpochMillis }
        if (silence != null && silence <= MAX_VEHICLE_SILENCE_MILLIS) {
            current += step
        } else {
            stretches += mutableListOf(step)
        }
    }
    return stretches
}

/** Standing still adds nothing to the path. */
private fun List<PathStep>.withoutNoise(): List<PathStep> {
    val kept = mutableListOf<PathStep>()
    forEach { step ->
        val meters = kept.lastOrNull()?.position?.distanceMetersTo(step.position)
        val least = if (step.isCertain) 1f else maxOf(MIN_PATH_STEP_METERS, step.accuracyMeters)
        if (meters == null || meters >= least) kept += step
    }
    return kept
}
