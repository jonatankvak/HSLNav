package com.helstop.core.data.ongoing

import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.RideStatus
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop
import java.util.Locale

/**
 * What the **Ongoing Journey** is doing right now, in plain language (`DESIGN.md` §7.2). The Journey Strip
 * and the notifications both take their words from here, so that they always say the same.
 */
sealed interface OngoingJourneyStatus {
    val title: String

    /** The ride is followed. The clock of the journey belongs between [vehicleLabel] and [note]. */
    sealed interface Moving : OngoingJourneyStatus {
        /** Such as "Tram 3", or null when nothing is known about the vehicle. */
        val vehicleLabel: String?
        val note: String?
    }

    /** The state says something, and the clock is no part of it. */
    sealed interface Message : OngoingJourneyStatus {
        val text: String
    }

    /** No **Ride** has started yet. */
    data class Looking(val isOffline: Boolean) : Moving {
        override val title: String = if (isOffline) RECORDING_OFFLINE else "Looking for your ride"
        override val vehicleLabel: String? = null
        override val note: String = if (isOffline) NO_INTERNET else "board any HSL vehicle"
    }

    /**
     * The player is on board.
     *
     * @property route null after "Not sure".
     * @property mode also known without a [route] when every possible vehicle has the same one.
     * @property nextStopName null when it is not known, and at the last stop of the trip.
     * @property lastStopName only known once the vehicle is there.
     * @property passedStopCount the stops of this **Ride** so far, without the next one.
     * @property isBetweenStops true when finishing now would lose the ride.
     */
    data class Riding(
        val route: VehicleRoute?,
        val mode: TransitMode?,
        val nextStopName: String?,
        val lastStopName: String?,
        val passedStopCount: Int,
        val isBetweenStops: Boolean,
        val isOffline: Boolean,
    ) : Moving {
        override val title: String = when {
            isOffline -> RECORDING_OFFLINE
            else -> nextStopName ?: lastStopName ?: "On your ride"
        }
        override val vehicleLabel: String? = route?.label ?: mode?.let { formatVehicleLabel(it, routeName = null) }
        override val note: String? = when {
            isOffline -> NO_INTERNET
            route == null -> "shared stops count"
            nextStopName != null -> "next stop"
            lastStopName != null -> "last stop"
            else -> null
        }

        /** What to ask before Finish, or null when finishing loses nothing. */
        val finishWarning: OngoingJourneyStatusCopy? = route?.takeIf { isBetweenStops }?.let {
            OngoingJourneyStatusCopy(
                title = "Still on ${it.label.lowercaseFirst()}?",
                text = "You're between stops. Finish now and this ride won't count.",
            )
        }
    }

    /** The last **Ride** counts, and no other one has started. */
    data class GotOff(val route: VehicleRoute?, val mode: TransitMode?, val stopCount: Int) : Message {
        override val title: String =
            "${route?.label ?: "Your ride"} counts · ${formatCount(stopCount, "stop")}"
        override val text: String = "Or board again. Ends by itself after ~15 min."
    }

    data class LocationProblem(val cause: LocationProblemCause) : Message {
        override val title: String =
            if (cause == LocationProblemCause.APPROXIMATE_ONLY) "Precise location is off" else "Location is off"
        override val text: String = "We can't see your ride without it."
    }

    /** @property isBeforeReveal true when the journey is finished. */
    data class Asking(val question: VehicleQuestion, val isBeforeReveal: Boolean) : Message {
        override val title: String = question.title
        override val text: String = question.hint(isBeforeReveal)
    }

    data object Checking : Message {
        override val title: String = "Checking your rides"
        override val text: String = "You can close the app. We'll tell you."
    }

    data object WaitingForInternet : Message {
        override val title: String = "Waiting for internet"
        override val text: String = "We'll check your offline stops for up to 24 hours. You can close the app."
    }

    data object RewardsReady : Message {
        override val title: String = "Your rewards are ready"
        override val text: String = "See them on your map."
    }

    /** @property reasons why each ride did not count, each named once. */
    data class NothingCounted(val reasons: List<String>, val hasPath: Boolean) : Message {
        override val title: String = "This one didn't count"
        override val text: String =
            (reasons + if (hasPath) "Your path is on the map, and nothing was saved." else "Nothing was saved.")
                .joinToString(" ")
    }
}

enum class LocationProblemCause { TURNED_OFF, NOT_ALLOWED, APPROXIMATE_ONLY }

/** A route as it is written on the vehicle, such as tram 3. [name] can be empty. */
data class VehicleRoute(val mode: TransitMode, val name: String) {
    val label: String = formatVehicleLabel(mode, name)
}

/** What a notification says about an **Ongoing Journey**. Android shows the clock of the journey itself. */
data class OngoingJourneyStatusCopy(
    val title: String,
    val text: String,
)

/** What the player has to know or decide now. An open question comes before everything else. */
val OngoingJourney.status: OngoingJourneyStatus
    get() = activeQuestion?.let { question ->
        OngoingJourneyStatus.Asking(question, isBeforeReveal = phase !is OngoingJourneyPhase.Tracking)
    } ?: statusOfPhase()

/**
 * [status] for a notification. A question only replaces it when the journey waits for the answer. Before
 * that, the question has its own notification, and this one keeps telling about the ride.
 */
fun OngoingJourney.statusCopy(): OngoingJourneyStatusCopy {
    val status = if (phase is OngoingJourneyPhase.Asking) status else statusOfPhase()
    return OngoingJourneyStatusCopy(
        title = status.title,
        text = when (status) {
            is OngoingJourneyStatus.Moving ->
                listOfNotNull(status.vehicleLabel, status.note).joinToString(" · ").uppercaseFirst()
            is OngoingJourneyStatus.Message -> status.text
        },
    )
}

private fun OngoingJourney.statusOfPhase(): OngoingJourneyStatus = when (phase) {
    is OngoingJourneyPhase.Tracking -> locationProblem() ?: ridingStatus() ?: gotOffStatus()
        ?: OngoingJourneyStatus.Looking(isOffline)
    is OngoingJourneyPhase.Settling ->
        if (isOffline || rides.any { it.status == RideStatus.PENDING }) {
            OngoingJourneyStatus.WaitingForInternet
        } else {
            OngoingJourneyStatus.Checking
        }
    is OngoingJourneyPhase.Ended.Accepted -> OngoingJourneyStatus.RewardsReady
    is OngoingJourneyPhase.Ended.NothingVerified -> OngoingJourneyStatus.NothingCounted(
        reasons = phase.rejected.map { it.reasonText() }.distinct().ifEmpty { listOf(NO_VEHICLE_MOVED_ALONG) },
        hasPath = path.size >= 2,
    )
}

private fun OngoingJourney.locationProblem(): OngoingJourneyStatus.LocationProblem? = when (location) {
    PlayerLocationStatus.TURNED_OFF -> LocationProblemCause.TURNED_OFF
    PlayerLocationStatus.PERMISSION_REQUIRED -> LocationProblemCause.NOT_ALLOWED
    PlayerLocationStatus.APPROXIMATE_ONLY -> LocationProblemCause.APPROXIMATE_ONLY
    PlayerLocationStatus.LOCATING, PlayerLocationStatus.AVAILABLE -> null
}?.let(OngoingJourneyStatus::LocationProblem)

/** Null when the player is not on board. Offline, a **Pending Ride** can still be going on. */
private fun OngoingJourney.ridingStatus(): OngoingJourneyStatus.Riding? {
    val ride = rides.lastOrNull()?.takeIf {
        it.status == RideStatus.ONGOING || (isOffline && it.status == RideStatus.PENDING)
    }
    val vehicle = currentVehicle
    if (ride == null && vehicle == null) return null
    val nextStop = vehicle?.tripStop(vehicle.nextStopId)
    return OngoingJourneyStatus.Riding(
        route = vehicle?.let { VehicleRoute(it.mode, it.routeName.trim()) } ?: ride?.route,
        mode = vehicle?.mode ?: ride?.sharedMode,
        nextStopName = nextStop?.name,
        lastStopName = if (nextStop == null) vehicle?.tripStop(vehicle.currentStopId)?.name else null,
        // At a stop, the ride already has it, but HSL calls it the next one until the vehicle leaves.
        passedStopCount = ride?.countedStops.orEmpty().count { it != nextStop?.transitLocationId },
        isBetweenStops = vehicle != null && vehicle.currentStopId == null && !hasLeftVehicle && !isOffline,
        isOffline = isOffline,
    )
}

private fun OngoingJourney.gotOffStatus(): OngoingJourneyStatus.GotOff? = rides.lastOrNull()
    ?.takeIf { it.status == RideStatus.VERIFIED && it.countedStops.isNotEmpty() }
    ?.let { OngoingJourneyStatus.GotOff(it.route, it.sharedMode, it.countedStops.size) }

/** Null when the player is not sure, or has not been asked yet. */
private val MatchedRide.route: VehicleRoute?
    get() = sharedRide()?.vehicle?.let { VehicleRoute(it.mode, it.routeName.trim()) }

private val MatchedRide.countedStops: Set<String> get() = sharedRide()?.transitLocationIds.orEmpty()

private fun LiveVehicle.tripStop(stopId: String?): VehicleTripStop? =
    trip?.stops?.firstOrNull { stopId != null && it.isAt(stopId) }

private val VehicleTripStop.name: String get() = parentStation?.name ?: location.name

private fun VehicleTripStop.isAt(stopId: String): Boolean = location.id == stopId || parentStation?.id == stopId

internal fun formatCount(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

internal fun String.lowercaseFirst(): String = replaceFirstChar { it.lowercase(Locale.ROOT) }

internal fun String.uppercaseFirst(): String = replaceFirstChar { it.uppercase(Locale.ROOT) }

private const val RECORDING_OFFLINE = "Recording offline"
private const val NO_INTERNET = "no internet"
