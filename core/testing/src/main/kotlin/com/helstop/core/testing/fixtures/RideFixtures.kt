package com.helstop.core.testing.fixtures

import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.PlayerLocationStatus
import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.model.LiveVehicle
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideStop
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehiclePositionSource
import com.helstop.core.model.VehicleTrip
import com.helstop.core.model.VehicleTripStop
import java.time.LocalDate

/** A tram that takes a minute between two of its [stops], which are both the ids and the names. */
fun sampleTramRide(
    route: String,
    vararg stops: String,
    startedAtEpochMillis: Long = 0L,
    vehicleNumber: Int = route.toInt(),
): Ride = Ride(
    vehicle = RideVehicle(
        id = LiveVehicleId(operatorId = 40, vehicleNumber = vehicleNumber),
        mode = TransitMode.TRAM,
        routeId = "HSL:$route",
        routeName = route,
        directionId = 0,
        tripId = null,
        serviceDate = null,
    ),
    stops = stops.mapIndexed { index, stop ->
        val location = sampleTransitLocation(
            id = stop,
            name = stop,
            kind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
        )
        RideStop(VehicleTripStop(location, parentStation = null), startedAtEpochMillis + index * STOP_INTERVAL_MILLIS)
    },
)

/**
 * An **Ongoing Journey** with a question about every ride in [undecided], each given as the vehicles
 * it fits. Every ride in [decided] has no question. [phase] gets the questions.
 */
fun sampleJourneyWithQuestions(
    undecided: List<List<Ride>>,
    phase: (List<VehicleQuestion>) -> OngoingJourneyPhase = OngoingJourneyPhase::Tracking,
    decided: List<Ride> = emptyList(),
): OngoingJourney {
    val undecidedRides = undecided.map { MatchedRide(RideStatus.ONGOING, it) }
    val rides = undecidedRides + decided.map { MatchedRide(RideStatus.VERIFIED, listOf(it)) }
    return OngoingJourney(
        id = "journey-with-questions",
        startedAtEpochMillis = 0L,
        phase = phase(undecidedRides.map(::VehicleQuestion)),
        rides = rides.sortedBy { it.options.first().exitStop.visitedAtEpochMillis },
    )
}

/**
 * An **Ongoing Journey** on [tram], which has passed every stop of it. The vehicle is between two stops,
 * or at [currentStop].
 */
fun sampleJourneyOnBoard(
    tram: Ride = sampleTramRide("3", "Lasipalatsi", "Rautatieasema"),
    nextStop: String = "Kaisaniemenkatu",
    currentStop: String? = null,
): OngoingJourney {
    val vehicle = checkNotNull(tram.vehicle)
    return OngoingJourney(
        id = "journey-on-board",
        startedAtEpochMillis = 0L,
        phase = OngoingJourneyPhase.Tracking(),
        rides = listOf(MatchedRide(RideStatus.ONGOING, listOf(tram))),
        currentVehicle = LiveVehicle(
            id = vehicle.id,
            mode = vehicle.mode,
            routeId = vehicle.routeId,
            routeName = vehicle.routeName,
            directionId = vehicle.directionId,
            position = HelsinkiTestCoordinates.Kallio,
            positionSource = VehiclePositionSource.GPS,
            positionAtEpochMillis = tram.exitStop.visitedAtEpochMillis,
            currentStopId = currentStop,
            nextStopId = nextStop,
            trip = VehicleTrip(
                id = "trip",
                serviceDate = LocalDate.of(2026, 12, 27),
                stops = tram.stops.map(RideStop::stop) + sampleTramRide("3", nextStop).stops.map(RideStop::stop),
            ),
        ),
        isBetweenStops = currentStop == null,
        location = PlayerLocationStatus.AVAILABLE,
    )
}

/** Finished, and waiting for an answer to every one of [questions], which are in travel order. */
fun sampleAskingPhase(questions: List<VehicleQuestion>): OngoingJourneyPhase.Asking = OngoingJourneyPhase.Asking(
    finishedAtEpochMillis = 60_000L,
    activeQuestion = questions.last(),
    earlierQuestions = questions.dropLast(1),
)

private const val STOP_INTERVAL_MILLIS: Long = 60_000L
