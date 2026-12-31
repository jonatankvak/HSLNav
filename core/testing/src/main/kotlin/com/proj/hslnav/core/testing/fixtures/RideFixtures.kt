package com.proj.hslnav.core.testing.fixtures

import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop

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
    val questions = undecided.map { VehicleQuestion(MatchedRide(RideStatus.ONGOING, it)) }
    val rides = questions.map(VehicleQuestion::ride) + decided.map { MatchedRide(RideStatus.VERIFIED, listOf(it)) }
    return OngoingJourney(
        id = "journey-with-questions",
        startedAtEpochMillis = 0L,
        phase = phase(questions),
        rides = rides.sortedBy { it.options.first().exitStop.visitedAtEpochMillis },
    )
}

/** Finished, and waiting for an answer to every one of [questions], which are in travel order. */
fun sampleAskingPhase(questions: List<VehicleQuestion>): OngoingJourneyPhase.Asking = OngoingJourneyPhase.Asking(
    finishedAtEpochMillis = 60_000L,
    activeQuestion = questions.last(),
    earlierQuestions = questions.dropLast(1),
)

private const val STOP_INTERVAL_MILLIS: Long = 60_000L
