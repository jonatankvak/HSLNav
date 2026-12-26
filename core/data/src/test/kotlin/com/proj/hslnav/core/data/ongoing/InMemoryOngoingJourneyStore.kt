package com.proj.hslnav.core.data.ongoing

import android.database.SQLException
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOfflinePeriod
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourney
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.database.ongoing.StoredPlayerFix
import com.proj.hslnav.core.database.ongoing.StoredVehicleAnswer
import com.proj.hslnav.core.database.ongoing.StoredVehicleSighting
import com.proj.hslnav.core.database.ongoing.StoredVehicleTrip

internal class InMemoryOngoingJourneyStore : OngoingJourneyStore {
    var saved: StoredOngoingJourney? = null
        private set
    var isFull = false

    override suspend fun load(): StoredOngoingJourney? = saved

    override suspend fun create(journey: StoredOngoingJourneyInfo) {
        checkSpace()
        saved = StoredOngoingJourney(journey, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }

    override suspend fun updateInfo(journey: StoredOngoingJourneyInfo) = change { it.copy(info = journey) }

    override suspend fun append(
        journeyId: String,
        fixes: List<StoredPlayerFix>,
        sightings: List<StoredVehicleSighting>,
        trips: List<StoredVehicleTrip>,
    ) = change {
        it.copy(fixes = it.fixes + fixes, sightings = it.sightings + sightings, trips = it.trips + trips)
    }

    override suspend fun replaceOfflinePeriods(journeyId: String, periods: List<StoredOfflinePeriod>) =
        change { it.copy(offlinePeriods = periods) }

    override suspend fun addAnswer(journeyId: String, answer: StoredVehicleAnswer) =
        change { it.copy(answers = it.answers + answer) }

    override suspend fun deleteVehicles(journeyId: String) =
        change { it.copy(sightings = emptyList(), trips = emptyList()) }

    override suspend fun delete(journeyId: String) {
        saved = null
    }

    private fun change(block: (StoredOngoingJourney) -> StoredOngoingJourney) {
        checkSpace()
        saved = saved?.let(block)
    }

    private fun checkSpace() {
        if (isFull) throw SQLException("database or disk is full")
    }
}
