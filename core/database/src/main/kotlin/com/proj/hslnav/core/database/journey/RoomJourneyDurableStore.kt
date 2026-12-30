package com.proj.hslnav.core.database.journey

import com.proj.hslnav.core.database.journey.internal.JourneyDao
import com.proj.hslnav.core.database.journey.internal.JourneyWithDetails
import com.proj.hslnav.core.database.journey.internal.toDomain
import com.proj.hslnav.core.database.journey.internal.toEntities
import com.proj.hslnav.core.model.Journey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class RoomJourneyDurableStore @Inject internal constructor(
    private val journeyDao: JourneyDao,
) : JourneyDurableStore {
    override fun observeJourneys(): Flow<List<Journey>> =
        journeyDao.observeJourneys().map { rows -> rows.map(JourneyWithDetails::toDomain) }

    override suspend fun getJourneys(): List<Journey> =
        journeyDao.getJourneys().map(JourneyWithDetails::toDomain)

    override suspend fun getJourneyById(id: String): Journey? =
        journeyDao.getJourneyById(id)?.toDomain()

    override suspend fun saveAcceptedJourney(journey: Journey) {
        val rows = journey.toEntities()
        journeyDao.insertJourneyWithDetails(
            journey = rows.journey,
            stops = rows.visitedStops,
            pathPoints = rows.pathPoints,
            rides = rows.rides,
        )
    }

    override suspend fun resetAllJourneys() {
        journeyDao.deleteAllJourneys()
    }
}
