package com.proj.hslnav.core.database.ongoing

import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehicleTrip

/**
 * Durable copy of the one **Ongoing Journey**, written as it happens so it survives the app being
 * closed. It stays on the phone and is deleted once the player has seen the result.
 */
interface OngoingJourneyStore {
    /**
     * Null when there is none. Leaves out the parts that another app version saved and this one
     * cannot read, because failing here would close the app at every start.
     */
    suspend fun load(): SavedOngoingJourney?

    /** Replaces the previous **Ongoing Journey**, if any. */
    suspend fun create(journeyId: String, startedAtEpochMillis: Long)

    /** Does nothing when the journey has been deleted. */
    suspend fun update(journeyId: String, finishedAtEpochMillis: Long?, outcome: OngoingJourneyOutcome?)

    /**
     * @param trips the **Vehicle Trips** of [sightings] that were not saved before. A sighting only
     * keeps which trip it belongs to, because the **Stops** of a trip take a lot of space.
     */
    suspend fun append(
        journeyId: String,
        fixes: List<PlayerFix>,
        sightings: List<LiveVehicle>,
        trips: List<VehicleTrip>,
    )

    suspend fun replaceOfflinePeriods(journeyId: String, periods: List<OfflinePeriod>)

    suspend fun addAnswer(journeyId: String, answer: VehicleAnswer)

    /** Vehicle positions take most of the space and are not needed after matching. */
    suspend fun deleteVehicles(journeyId: String)

    suspend fun delete(journeyId: String)
}

/**
 * Everything saved about the **Ongoing Journey** [id], in the order it was saved.
 *
 * @property outcome null until it has been accepted or found to have no rides.
 */
data class SavedOngoingJourney(
    val id: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long? = null,
    val outcome: OngoingJourneyOutcome? = null,
    val fixes: List<PlayerFix> = emptyList(),
    val sightings: List<LiveVehicle> = emptyList(),
    val offlinePeriods: List<OfflinePeriod> = emptyList(),
    val answers: List<VehicleAnswer> = emptyList(),
)
