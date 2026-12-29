package com.proj.hslnav.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class MatchedRideTest {
    @Test
    fun notSureKeepsStationsThatBothTrainsServeFromDifferentPlatforms() {
        val slow = ride(TransitMode.COMMUTER_RAIL, stop("P1", "Pasila"), stop("O1", "Oulunkyla"), stop("K1", "Kapyla"))
        val fast = ride(TransitMode.COMMUTER_RAIL, stop("P2", "Pasila"), stop("K2", "Kapyla"))

        val shared = checkNotNull(undecided(slow, fast).sharedRide())

        assertEquals(listOf("P1", "K1"), shared.stops.map { it.stop.location.id })
        assertEquals("P1" to "K1", shared.boardingStop.stop.location.id to shared.exitStop.stop.location.id)
        assertEquals(TransitMode.COMMUTER_RAIL, shared.mode)
        assertNull(shared.vehicle)
    }

    @Test
    fun notSureBetweenDifferentModesKeepsTheStationsButNotTheMode() {
        val metro = ride(TransitMode.METRO, stop("M1", "Kamppi"), stop("M2", "Rautatientori"))
        val bus = ride(TransitMode.BUS, stop("B1", "Kamppi"), stop("B2", "Rautatientori"), stop("B3"))

        val shared = checkNotNull(undecided(metro, bus).sharedRide())

        assertEquals(listOf("Kamppi", "Rautatientori"), shared.stops.map { it.stop.transitLocationId })
        assertNull(shared.mode)
    }

    @Test
    fun notSureKeepsNothingWhenNothingIsShared() {
        val tram = ride(TransitMode.TRAM, stop("A"), stop("B"))
        val other = ride(TransitMode.TRAM, stop("C"), stop("D"))

        assertNull(undecided(tram, other).sharedRide())
    }

    @Test
    fun notSureKeepsNoModeWhenOnlyAVehicleThatIsNotOfferedHasAnotherOne() {
        val tram = ride(TransitMode.TRAM, stop("A1", "A"), stop("B1", "B"))
        val busAlongside = ride(TransitMode.BUS, stop("A2", "A"), stop("B2", "B"))
        val otherTram = ride(TransitMode.TRAM, stop("A1", "A"), stop("C1", "C"))
        val matched = undecided(tram, busAlongside, otherTram)

        assertEquals(listOf(tram, otherTram), matched.choices)
        assertNull(checkNotNull(matched.sharedRide()).mode)
    }

    @Test
    fun aTrainThatStopsAtTwoPlatformsOfAStationIsNoOtherChoice() {
        val once = ride(TransitMode.COMMUTER_RAIL, stop("P1", "Pasila"), stop("K1", "Kapyla"))
        val twice = ride(TransitMode.COMMUTER_RAIL, stop("P1", "Pasila"), stop("P2", "Pasila"), stop("K1", "Kapyla"))

        val matched = undecided(once, twice)

        assertFalse(matched.isUndecided)
        assertEquals("the best match counts", once, matched.sharedRide())
    }

    private fun undecided(vararg options: Ride) = MatchedRide(RideStatus.VERIFIED, options.toList())

    private fun ride(mode: TransitMode, vararg stops: VehicleTripStop) = Ride(
        vehicle = RideVehicle(LiveVehicleId(1, 1), mode, "HSL:1", "1", 0, tripId = null, serviceDate = null),
        stops = stops.mapIndexed { index, stop -> RideStop(stop, visitedAtEpochMillis = index * 60_000L) },
    )

    private fun stop(id: String, station: String? = null) = VehicleTripStop(
        location = location(id, TransitLocationKind.STOP),
        parentStation = station?.let { location(it, TransitLocationKind.STATION) },
    )

    private fun location(id: String, kind: TransitLocationKind) =
        TransitLocation(id, id, GeoPoint(60.17, 24.94), kind, modes = emptySet())
}
