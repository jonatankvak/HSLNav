package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trains are named after their route, and their stops are platforms such as "Pasila-K". */
class VehicleAnswerTest {
    @Test
    fun theChosenTrainStaysWhenTheOtherOneServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val chosen = VehicleAnswer(question(asked), chosen = vehicleId("I"))

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala"))

        assertEquals("I", finished.answered(chosen).routeName())
    }

    @Test
    fun notSureStaysWhenBothTrainsServedTheSameStationsInTheEnd() {
        val asked = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila"))
        val notSure = VehicleAnswer(question(asked), chosen = null)

        val finished = ride(train("K", "Pasila", "Ilmala"), train("I", "Pasila", "Ilmala")).answered(notSure)

        assertNull(finished.routeName())
        assertEquals(TransitMode.COMMUTER_RAIL, finished.options.single().mode)
        assertEquals(setOf("Pasila", "Ilmala"), finished.options.single().transitLocationIds)
    }

    @Test
    fun theAnswerStaysWhenAnotherTrainWithTheSameStationsBecomesTheBetterMatch() {
        val k = train("K", "Pasila", "Kapyla")
        val alongside = train("T", "Pasila", "Kapyla")
        val i = train("I", "Pasila", "Ilmala")
        val question = question(ride(k, alongside, i))
        assertEquals(listOf("K", "I"), question.options.map { it.vehicle?.routeName })

        val later = ride(alongside, k, i)

        assertEquals("K", later.answered(VehicleAnswer(question, vehicleId("K"))).routeName())
        val notSure = later.answered(VehicleAnswer(question, chosen = null))
        assertEquals(emptyList<VehicleQuestion>(), listOf(notSure).questions())
        assertEquals(setOf("Pasila"), notSure.options.single().transitLocationIds)
    }

    @Test
    fun notSureNoLongerMattersWhenOnlyOneOfTheOfferedTrainsIsLeft() {
        val notSure = VehicleAnswer(question(ride(train("K", "Pasila"), train("I", "Ilmala"))), chosen = null)

        assertEquals("K", ride(train("K", "Pasila", "Kapyla")).answered(notSure).routeName())
    }

    @Test
    fun aTrainThatWasNotOfferedIsAskedAboutAgain() {
        val notSure = VehicleAnswer(question(ride(train("K", "Pasila"), train("I", "Ilmala"))), chosen = null)

        val withNewTrain = ride(train("K", "Pasila"), train("I", "Ilmala"), train("P", "Huopalahti"))

        val askedAgain = question(withNewTrain.answered(notSure))
        assertEquals(listOf("K", "I", "P"), askedAgain.options.map { it.vehicle?.routeName })
    }

    @Test
    fun aTrainThatIsOnlyBehindIsNoReasonToAskDuringTheRide() {
        val ahead = train("K", "Pasila", "Ilmala")
        val behind = ride(ahead, train("I", "Pasila"), status = RideStatus.ONGOING)
        val elsewhere = ride(ahead, train("I", "Pasila", "Kapyla"), status = RideStatus.ONGOING)

        assertEquals(emptyList<VehicleQuestion>(), listOf(behind).questions())
        assertEquals(1, listOf(elsewhere).questions().size)
        assertEquals("the ride is over", 1, listOf(behind.copy(status = RideStatus.VERIFIED)).questions().size)
    }

    @Test
    fun aRideWithNothingSharedIsDroppedDuringTheJourneyAndTheOthersStay() {
        val sure = ride(train("U", "Kamppi", "Pasila"))
        val unsure = ride(train("K", "Kapyla"), train("I", "Ilmala"))
        val matches = RideMatches(listOf(sure, unsure), rejected = emptyList(), vehiclesToFollow = emptySet())

        val answered = matches.withAnswers(listOf(VehicleAnswer(question(unsure), chosen = null)))

        assertEquals(listOf(sure), answered.rides)
        assertEquals(listOf(RideRejectionReason.NOTHING_SHARED), answered.rejected.map { it.reason })
    }

    private fun question(ride: MatchedRide): VehicleQuestion = listOf(ride).questions().single()

    private fun MatchedRide.answered(answer: VehicleAnswer): MatchedRide {
        val answered = RideMatches(listOf(this), rejected = emptyList(), vehiclesToFollow = emptySet())
            .withAnswers(listOf(answer))
        assertTrue(answered.rejected.isEmpty())
        return answered.rides.single()
    }

    private fun MatchedRide.routeName(): String? = checkNotNull(sharedRide()).vehicle?.routeName

    private fun ride(vararg options: Ride, status: RideStatus = RideStatus.VERIFIED) =
        MatchedRide(status, options.toList())

    private fun train(route: String, vararg stations: String) = Ride(
        vehicle = RideVehicle(
            id = vehicleId(route),
            mode = TransitMode.COMMUTER_RAIL,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = null,
            serviceDate = null,
        ),
        stops = stations.mapIndexed { index, station -> RideStop(platform(route, station), index * 60_000L) },
    )

    private fun vehicleId(route: String) = LiveVehicleId(operatorId = 90, vehicleNumber = route.single().code)

    private fun platform(route: String, station: String) = VehicleTripStop(
        location = location("$station-$route", TransitLocationKind.STOP),
        parentStation = location(station, TransitLocationKind.STATION),
    )

    private fun location(id: String, kind: TransitLocationKind) = TransitLocation(
        id = id,
        name = id,
        position = GeoPoint(latitude = 60.2, longitude = 24.93),
        kind = kind,
        modes = setOf(TransitMode.COMMUTER_RAIL),
    )
}
