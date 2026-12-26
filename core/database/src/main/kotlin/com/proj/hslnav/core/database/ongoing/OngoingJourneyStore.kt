package com.proj.hslnav.core.database.ongoing

/**
 * Durable copy of the one **Ongoing Journey**, written as it happens so it survives the app being
 * closed. It stays on the phone and is deleted once the player has seen the result.
 */
interface OngoingJourneyStore {
    /** Null when there is none. */
    suspend fun load(): StoredOngoingJourney?

    /** Replaces the previous **Ongoing Journey**, if any. */
    suspend fun create(journey: StoredOngoingJourneyInfo)

    /** Does nothing when the journey has been deleted. */
    suspend fun updateInfo(journey: StoredOngoingJourneyInfo)

    suspend fun append(
        journeyId: String,
        fixes: List<StoredPlayerFix>,
        sightings: List<StoredVehicleSighting>,
        trips: List<StoredVehicleTrip>,
    )

    suspend fun replaceOfflinePeriods(journeyId: String, periods: List<StoredOfflinePeriod>)

    suspend fun addAnswer(journeyId: String, answer: StoredVehicleAnswer)

    /** Vehicle positions take most of the space and are not needed after matching. */
    suspend fun deleteVehicles(journeyId: String)

    suspend fun delete(journeyId: String)
}
