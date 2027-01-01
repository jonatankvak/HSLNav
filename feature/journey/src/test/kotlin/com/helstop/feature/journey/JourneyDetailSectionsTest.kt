package com.helstop.feature.journey

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyRide
import com.helstop.core.model.JourneyRideVehicle
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JourneyDetailSectionsTest {
    private val metro = JourneyRideVehicle(TransitMode.METRO, "HSL:31M1", "M1", 0, null, null)
    private val tram = JourneyRideVehicle(TransitMode.TRAM, "HSL:1003", "3", 0, null, null)

    @Test
    fun aChangeBetweenTwoPlatformsIsTwoRidesWithTheTimeBetweenThem() {
        val sections = sectionsOf(
            stops = listOf(
                stop("yliopisto", minute = 0),
                stop("hakaniemi-metro", minute = 2, station = "Hakaniemi"),
                stop("hakaniemi-tram", minute = 9, station = "Hakaniemi"),
                stop("karhupuisto", minute = 12),
            ),
            rides = listOf(
                ride(metro, "yliopisto", 0, "hakaniemi-metro", 2),
                ride(tram, "hakaniemi-tram", 9, "karhupuisto", 12),
            ),
        )

        assertEquals(listOf("Metro M1", "Tram 3"), sections.map { it.ride?.name })
        assertEquals(listOf(null, minutes(7)), sections.map { it.changeMillis })
        assertEquals(
            listOf(listOf("yliopisto", "Hakaniemi"), listOf("Hakaniemi", "karhupuisto")),
            sections.map { section -> section.stops.map { it.name } },
        )
        assertEquals(
            "a station is new only once",
            listOf(listOf(true, true), listOf(false, true)),
            sections.map { section -> section.stops.map { it.isNew } },
        )
    }

    @Test
    fun aStopSavedOnceForAChangeIsOnBothRidesWithItsOwnTimes() {
        val sections = sectionsOf(
            stops = listOf(stop("a", minute = 0), stop("b", minute = 5), stop("c", minute = 15)),
            rides = listOf(ride(tram, "a", 0, "b", 5), ride(tram, "b", 11, "c", 15)),
        )

        assertEquals(
            listOf(listOf("a" to minutes(0), "b" to minutes(5)), listOf("b" to minutes(11), "c" to minutes(15))),
            sections.map { section -> section.stops.map { it.name to it.visitedAtEpochMillis } },
        )
    }

    @Test
    fun aRideThatPassesItsExitStopTwiceEndsAtTheSecondVisit() {
        val sections = sectionsOf(
            stops = listOf(stop("a", 0), stop("b", 2), stop("c", 4), stop("b", 6)),
            rides = listOf(ride(tram, "a", 0, "b", 6)),
        )

        assertEquals(listOf("a", "b", "c", "b"), sections.single().stops.map { it.name })
    }

    @Test
    fun aRideWithOnlyOneCertainStopShowsItOnce() {
        val sections = sectionsOf(stops = listOf(stop("a", 0)), rides = listOf(ride(null, "a", 0, "a", 0)))

        assertEquals(listOf("a"), sections.single().stops.map { it.name })
    }

    @Test
    fun aRideWithOnlyOneCertainStopDoesNotReachALaterVisitToThatStop() {
        val sections = sectionsOf(
            stops = listOf(stop("a", 0), stop("b", 5), stop("c", 20), stop("b", 25)),
            rides = listOf(ride(tram, "a", 0, "b", 5), ride(null, "b", 11, "b", 11), ride(tram, "c", 20, "b", 25)),
        )

        assertEquals(
            listOf(listOf("a", "b"), listOf("b"), listOf("c", "b")),
            sections.map { section -> section.stops.map { it.name } },
        )
    }

    @Test
    fun withoutRidesAllStopsAreOneSectionWithoutARide() {
        val section = sectionsOf(stops = listOf(stop("a", 0), stop("b", 2)), rides = emptyList()).single()

        assertNull(section.ride)
        assertNull(section.changeMillis)
        assertEquals(listOf("a", "b"), section.stops.map { it.name })
    }

    @Test
    fun ridesThatDoNotCoverEveryStopNeverHideOne() {
        val stops = listOf(stop("a", 0), stop("b", 2), stop("c", 4))

        listOf(
            ride(tram, "a", 0, "b", 2),
            ride(tram, "b", 2, "c", 4),
            ride(tram, "a", 0, "elsewhere", 4),
        ).forEach { ride ->
            val section = sectionsOf(stops, listOf(ride)).single()
            assertEquals(listOf("a", "b", "c"), section.stops.map { it.name })
            assertNull(section.ride)
        }
    }

    @Test
    fun ridesAreNamedByWhatIsKnown() {
        assertEquals("Metro M1", ride(metro, "a", 0, "b", 1).toLabel().name)
        assertEquals("Tram, not sure which", ride(null, "a", 0, "b", 1).copy(mode = TransitMode.TRAM).toLabel().name)
        assertEquals("Vehicle not known", ride(null, "a", 0, "b", 1).toLabel().name)
        assertEquals("Vehicle 7", JourneyRideLabel(TransitMode.OTHER, "7").name)
    }

    @Test
    fun unknownRidesAreSpokenOnce() {
        val unknown = JourneyRideLabel(mode = null, routeName = null)

        assertEquals("Vehicle not known", listOf(unknown, unknown).spokenText())
        assertEquals(
            "Metro M1, Vehicle not known",
            listOf(JourneyRideLabel(TransitMode.METRO, "M1"), unknown).spokenText(),
        )
    }

    private fun sectionsOf(stops: List<JourneyVisitedStop>, rides: List<JourneyRide>): List<JourneyDetailSection> {
        val journey = Journey(
            id = "journey",
            title = "Journey",
            source = JourneySource.LIVE_GPS,
            startedAtEpochMillis = 0L,
            finishedAtEpochMillis = minutes(60),
            visitedStops = stops,
            path = emptyList(),
            rides = rides,
        )
        return ProgressionEngine.deriveHistory(listOf(journey), territories = emptyList()).single().toDetail().sections
    }

    private fun stop(id: String, minute: Int, station: String? = null) = JourneyVisitedStop(
        stopId = id,
        stopName = id,
        stopPosition = Position,
        stopKind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
        visitedAtEpochMillis = minutes(minute),
        parentStationId = station,
        parentStationName = station,
        parentStationPosition = station?.let { Position },
    )

    private fun ride(vehicle: JourneyRideVehicle?, from: String, boarded: Int, to: String, exited: Int) = JourneyRide(
        vehicle = vehicle,
        boardingStopId = from,
        boardedAtEpochMillis = minutes(boarded),
        exitStopId = to,
        exitedAtEpochMillis = minutes(exited),
    )

    private fun minutes(count: Int) = count * 60_000L

    private companion object {
        val Position = GeoPoint(60.1789, 24.9500)
    }
}
