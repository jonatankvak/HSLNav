package com.proj.hslnav.core.database.ongoing

import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyLogDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyWithLog
import com.proj.hslnav.core.database.ongoing.internal.encodeOutcome
import com.proj.hslnav.core.database.ongoing.internal.toDomain
import com.proj.hslnav.core.database.ongoing.internal.toEntity
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.OfflinePeriod
import com.proj.hslnav.core.model.OngoingJourneyOutcome
import com.proj.hslnav.core.model.PlayerFix
import com.proj.hslnav.core.model.VehicleAnswer
import com.proj.hslnav.core.model.VehicleTrip
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomOngoingJourneyStore @Inject internal constructor(
    private val dao: OngoingJourneyDao,
    private val logDao: OngoingJourneyLogDao,
) : OngoingJourneyStore {
    override suspend fun load(): SavedOngoingJourney? = dao.getJourney()?.let(OngoingJourneyWithLog::toDomain)

    override suspend fun create(journeyId: String, startedAtEpochMillis: Long) = dao.replaceJourney(
        OngoingJourneyEntity(
            id = journeyId,
            startedAtEpochMillis = startedAtEpochMillis,
            finishedAtEpochMillis = null,
            outcome = null,
        ),
    )

    override suspend fun update(journeyId: String, finishedAtEpochMillis: Long?, outcome: OngoingJourneyOutcome?) =
        dao.updateJourney(journeyId, finishedAtEpochMillis, outcome?.let(::encodeOutcome))

    override suspend fun append(
        journeyId: String,
        fixes: List<PlayerFix>,
        sightings: List<LiveVehicle>,
        trips: List<VehicleTrip>,
    ) = logDao.append(
        fixes = fixes.map { it.toEntity(journeyId) },
        sightings = sightings.map { it.toEntity(journeyId) },
        trips = trips.map { it.toEntity(journeyId) },
    )

    override suspend fun replaceOfflinePeriods(journeyId: String, periods: List<OfflinePeriod>) =
        dao.replaceOfflinePeriods(journeyId, periods.map { it.toEntity(journeyId) })

    override suspend fun addAnswer(journeyId: String, answer: VehicleAnswer) =
        dao.insertAnswer(answer.toEntity(journeyId))

    override suspend fun deleteVehicles(journeyId: String) = logDao.deleteVehicles(journeyId)

    override suspend fun delete(journeyId: String) = dao.deleteJourney(journeyId)
}
