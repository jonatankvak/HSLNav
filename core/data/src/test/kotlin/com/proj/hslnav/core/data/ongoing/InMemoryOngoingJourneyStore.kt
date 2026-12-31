package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.SavedOngoingJourney
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehicleTrip

/** Like the real one, a sighting only finds its trip again when the trip was saved too. */
internal class InMemoryOngoingJourneyStore : OngoingJourneyStore {
    var saved: SavedOngoingJourney? = null
        private set
    var savedTrips = emptyList<VehicleTrip>()
        private set
    var isFull = false

    override suspend fun load(): SavedOngoingJourney? = saved?.let { journey ->
        val trips = savedTrips.associateBy { it.id to it.serviceDate }
        journey.copy(
            sightings = journey.sightings.map { it.copy(trip = trips[it.trip?.id to it.trip?.serviceDate]) },
        )
    }

    override suspend fun create(journeyId: String, startedAtEpochMillis: Long) {
        checkSpace()
        saved = SavedOngoingJourney(journeyId, startedAtEpochMillis)
        savedTrips = emptyList()
    }

    override suspend fun update(journeyId: String, finishedAtEpochMillis: Long?, outcome: OngoingJourneyOutcome?) =
        change { it.copy(finishedAtEpochMillis = finishedAtEpochMillis, outcome = outcome) }

    override suspend fun append(
        journeyId: String,
        fixes: List<PlayerFix>,
        sightings: List<LiveVehicle>,
        trips: List<VehicleTrip>,
    ) {
        change { it.copy(fixes = it.fixes + fixes, sightings = it.sightings + sightings) }
        savedTrips = savedTrips + trips
    }

    override suspend fun replaceOfflinePeriods(journeyId: String, periods: List<OfflinePeriod>) =
        change { it.copy(offlinePeriods = periods) }

    override suspend fun addAnswer(journeyId: String, answer: VehicleAnswer) =
        change { it.copy(answers = it.answers + answer) }

    override suspend fun deleteVehicles(journeyId: String) {
        change { it.copy(sightings = emptyList()) }
        savedTrips = emptyList()
    }

    override suspend fun delete(journeyId: String) {
        checkSpace()
        if (saved?.id != journeyId) return
        saved = null
        savedTrips = emptyList()
    }

    private fun change(block: (SavedOngoingJourney) -> SavedOngoingJourney) {
        checkSpace()
        saved = saved?.let(block)
    }

    private fun checkSpace() {
        if (isFull) throw SQLException("database or disk is full")
    }
}
