package com.proj.hslnav.core.database.ongoing

import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyAnswerEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneySightingEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyTripEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyWithLog
import com.proj.hslnav.core.database.ongoing.internal.encodeOutcome
import com.proj.hslnav.core.database.ongoing.internal.toDomain
import com.proj.hslnav.core.database.ongoing.internal.toEntity
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The texts here are what earlier app versions saved, so they must stay readable and unchanged. */
class OngoingJourneyRowsTest {
    private val trip = VehicleTrip(
        id = "HSL:1004_1",
        serviceDate = LocalDate.of(2026, 12, 27),
        stops = listOf(
            VehicleTripStop(
                location = location("HSL:1", TransitLocationKind.STOP),
                parentStation = location("HSL:S1", TransitLocationKind.STATION),
            ),
            VehicleTripStop(location("HSL:2", TransitLocationKind.STOP), parentStation = null),
        ),
    )
    private val tripRow = OngoingJourneyTripEntity(
        journeyId = "live",
        tripId = "HSL:1004_1",
        serviceDate = "2026-12-27",
        stops = """[{"location":${locationJson("HSL:1", "STOP")},"parent":${locationJson("HSL:S1", "STATION")}},""" +
            """{"location":${locationJson("HSL:2", "STOP")}}]""",
    )
    private val sighting = LiveVehicle(
        id = LiveVehicleId(40, 446),
        mode = TransitMode.TRAM,
        routeId = "HSL:1004",
        routeName = "4",
        directionId = 1,
        position = GeoPoint(60.17, 24.94),
        positionSource = VehiclePositionSource.GPS,
        positionAtEpochMillis = 2_000L,
        currentStopId = "HSL:1",
        nextStopId = null,
        trip = trip,
    )
    private val sightingRow = OngoingJourneySightingEntity(
        journeyId = "live",
        operatorId = 40,
        vehicleNumber = 446,
        mode = "TRAM",
        routeId = "HSL:1004",
        routeName = "4",
        directionId = 1,
        latitude = 60.17,
        longitude = 24.94,
        positionSource = "GPS",
        atEpochMillis = 2_000L,
        currentStopId = "HSL:1",
        nextStopId = null,
        tripId = "HSL:1004_1",
        serviceDate = "2026-12-27",
    )
    private val outcome = OngoingJourneyOutcome(
        acceptedJourneyId = "live",
        rejected = listOf(
            RejectedRide(
                vehicle = RideVehicle(
                    id = LiveVehicleId(40, 446),
                    mode = TransitMode.TRAM,
                    routeId = "HSL:1004",
                    routeName = "4",
                    directionId = 1,
                    tripId = "HSL:1004_1",
                    serviceDate = LocalDate.of(2026, 12, 27),
                ),
                reason = RideRejectionReason.NOT_LEFT_AT_STOP,
                startedAtEpochMillis = 1_000L,
                endedAtEpochMillis = 2_000L,
            ),
            RejectedRide(null, RideRejectionReason.NO_MATCHING_VEHICLE, 3_000L, 4_000L),
        ),
    )
    private val outcomeText = """{"acceptedJourneyId":"live","rejected":[""" +
        """{"reason":"NOT_LEFT_AT_STOP","startedAt":1000,"endedAt":2000,"vehicle":{"operatorId":40,"number":446,""" +
        """"mode":"TRAM","routeId":"HSL:1004","routeName":"4","directionId":1,"tripId":"HSL:1004_1",""" +
        """"serviceDate":"2026-12-27"}},""" +
        """{"reason":"NO_MATCHING_VEHICLE","startedAt":3000,"endedAt":4000}]}"""

    @Test
    fun sightingsKeepTheirFormatAndFindTheirTripAgain() {
        assertEquals(tripRow, trip.toEntity("live"))
        assertEquals(sightingRow, sighting.toEntity("live"))

        val withoutTrip = sightingRow.copy(rowId = 1, tripId = null, serviceDate = null)
        val loaded = saved(sightings = listOf(sightingRow.copy(rowId = 2), withoutTrip), trips = listOf(tripRow))

        assertEquals(listOf(sighting.copy(trip = null), sighting), loaded.sightings)
    }

    @Test
    fun theOutcomeKeepsItsFormat() {
        assertEquals(outcomeText, encodeOutcome(outcome))
        assertEquals("{}", encodeOutcome(OngoingJourneyOutcome(null, emptyList())))

        assertEquals(outcome, saved(outcome = outcomeText).outcome)
        assertEquals(OngoingJourneyOutcome(null, emptyList()), saved(outcome = """{"addedLater":1}""").outcome)
        assertNull(saved(outcome = null).outcome)
    }

    @Test
    fun answersKeepTheirFormat() {
        val chosen = VehicleAnswer(
            rideStartedAtEpochMillis = 1_000L,
            offered = listOf(listOf(LiveVehicleId(40, 447), LiveVehicleId(40, 446)), listOf(LiveVehicleId(90, 12))),
            chosen = listOf(LiveVehicleId(40, 447), LiveVehicleId(40, 446)),
        )
        val notSure = chosen.copy(chosen = emptyList())
        val chosenRow = answerRow(offered = "40/447+40/446,90/12", chosen = "40/447+40/446")
        val notSureRow = answerRow(offered = "40/447+40/446,90/12", chosen = null)

        assertEquals(chosenRow, chosen.toEntity("live"))
        assertEquals(notSureRow, notSure.toEntity("live"))
        assertEquals(
            listOf(chosen, notSure),
            saved(answers = listOf(notSureRow.copy(rowId = 2), chosenRow.copy(rowId = 1))).answers,
        )
    }

    @Test
    fun partsThatCannotBeReadAreLeftOut() {
        val loaded = saved(
            outcome = "not json",
            sightings = listOf(sightingRow, sightingRow.copy(mode = "HOVERCRAFT"), sightingRow.copy(latitude = 91.0)),
            trips = listOf(tripRow.copy(stops = "broken")),
            answers = listOf(answerRow(offered = "tram", chosen = null)),
        )

        assertEquals(OngoingJourneyOutcome(null, emptyList()), loaded.outcome)
        assertEquals(listOf(sighting.copy(trip = null)), loaded.sightings)
        assertEquals(emptyList<VehicleAnswer>(), loaded.answers)
        val wrongDate = saved(
            sightings = listOf(sightingRow.copy(serviceDate = "today")),
            trips = listOf(tripRow.copy(serviceDate = "today")),
        )
        assertEquals(listOf(sighting.copy(trip = null)), wrongDate.sightings)
    }

    private fun saved(
        outcome: String? = null,
        sightings: List<OngoingJourneySightingEntity> = emptyList(),
        trips: List<OngoingJourneyTripEntity> = emptyList(),
        answers: List<OngoingJourneyAnswerEntity> = emptyList(),
    ): SavedOngoingJourney = OngoingJourneyWithLog(
        journey = OngoingJourneyEntity("live", 1_000L, finishedAtEpochMillis = null, outcome),
        fixes = emptyList(),
        sightings = sightings,
        trips = trips,
        offlinePeriods = emptyList(),
        answers = answers,
    ).toDomain()

    private fun answerRow(offered: String, chosen: String?) = OngoingJourneyAnswerEntity(
        journeyId = "live",
        rideStartedAtEpochMillis = 1_000L,
        offeredVehiclesCsv = offered,
        chosenVehicle = chosen,
    )

    private fun location(id: String, kind: TransitLocationKind) = TransitLocation(
        id = id,
        name = "Kamppi",
        position = GeoPoint(60.17, 24.94),
        kind = kind,
        modes = setOf(TransitMode.TRAM, TransitMode.BUS),
    )

    private fun locationJson(id: String, kind: String) =
        """{"id":"$id","name":"Kamppi","latitude":60.17,"longitude":24.94,"kind":"$kind","modes":["TRAM","BUS"]}"""
}
