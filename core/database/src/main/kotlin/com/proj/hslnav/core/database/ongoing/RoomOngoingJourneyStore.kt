package com.proj.hslnav.core.database.ongoing

import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyAnswerEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyFixEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyLogDao
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyOfflinePeriodEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneySightingEntity
import com.proj.hslnav.core.database.ongoing.internal.OngoingJourneyTripEntity
import javax.inject.Inject
import javax.inject.Singleton

private const val VEHICLE_SEPARATOR = ","

@Singleton
class RoomOngoingJourneyStore internal constructor(
    private val dao: OngoingJourneyDao,
    private val logDao: OngoingJourneyLogDao,
) : OngoingJourneyStore {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(
        dao = databaseProvider.ongoingJourneyDao(),
        logDao = databaseProvider.ongoingJourneyLogDao(),
    )

    override suspend fun load(): StoredOngoingJourney? = dao.getJourney()?.let { journey ->
        StoredOngoingJourney(
            info = StoredOngoingJourneyInfo(
                id = journey.id,
                startedAtEpochMillis = journey.startedAtEpochMillis,
                finishedAtEpochMillis = journey.finishedAtEpochMillis,
                outcome = journey.outcome,
            ),
            fixes = logDao.getFixes(journey.id).map(OngoingJourneyFixEntity::toStored),
            sightings = logDao.getSightings(journey.id).map(OngoingJourneySightingEntity::toStored),
            trips = logDao.getTrips(journey.id).map { StoredVehicleTrip(it.tripId, it.serviceDate, it.stops) },
            offlinePeriods = dao.getOfflinePeriods(journey.id)
                .map { StoredOfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
            answers = dao.getAnswers(journey.id).map { answer ->
                StoredVehicleAnswer(
                    rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
                    offeredVehicles = answer.offeredVehiclesCsv
                        .split(VEHICLE_SEPARATOR)
                        .filter(String::isNotBlank)
                        .toSet(),
                    chosenVehicle = answer.chosenVehicle,
                )
            },
        )
    }

    override suspend fun create(journey: StoredOngoingJourneyInfo) = dao.replaceJourney(
        OngoingJourneyEntity(
            id = journey.id,
            startedAtEpochMillis = journey.startedAtEpochMillis,
            finishedAtEpochMillis = journey.finishedAtEpochMillis,
            outcome = journey.outcome,
        ),
    )

    override suspend fun updateInfo(journey: StoredOngoingJourneyInfo) =
        dao.updateJourney(journey.id, journey.finishedAtEpochMillis, journey.outcome)

    override suspend fun append(
        journeyId: String,
        fixes: List<StoredPlayerFix>,
        sightings: List<StoredVehicleSighting>,
        trips: List<StoredVehicleTrip>,
    ) = logDao.append(
        fixes = fixes.map { it.toEntity(journeyId) },
        sightings = sightings.map { it.toEntity(journeyId) },
        trips = trips.map { OngoingJourneyTripEntity(journeyId, it.tripId, it.serviceDate, it.stops) },
    )

    override suspend fun replaceOfflinePeriods(journeyId: String, periods: List<StoredOfflinePeriod>) =
        dao.replaceOfflinePeriods(
            journeyId = journeyId,
            periods = periods.map {
                OngoingJourneyOfflinePeriodEntity(
                    journeyId = journeyId,
                    startedAtEpochMillis = it.startedAtEpochMillis,
                    endedAtEpochMillis = it.endedAtEpochMillis,
                )
            },
        )

    override suspend fun addAnswer(journeyId: String, answer: StoredVehicleAnswer) = dao.insertAnswer(
        OngoingJourneyAnswerEntity(
            journeyId = journeyId,
            rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
            offeredVehiclesCsv = answer.offeredVehicles.sorted().joinToString(VEHICLE_SEPARATOR),
            chosenVehicle = answer.chosenVehicle,
        ),
    )

    override suspend fun deleteVehicles(journeyId: String) = logDao.deleteVehicles(journeyId)

    override suspend fun delete(journeyId: String) = dao.deleteJourney()
}

private fun StoredPlayerFix.toEntity(journeyId: String) = OngoingJourneyFixEntity(
    journeyId = journeyId,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    atEpochMillis = atEpochMillis,
    isFake = isFake,
)

private fun OngoingJourneyFixEntity.toStored() = StoredPlayerFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracyMeters,
    atEpochMillis = atEpochMillis,
    isFake = isFake,
)

private fun StoredVehicleSighting.toEntity(journeyId: String) = OngoingJourneySightingEntity(
    journeyId = journeyId,
    operatorId = operatorId,
    vehicleNumber = vehicleNumber,
    mode = mode,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    latitude = latitude,
    longitude = longitude,
    positionSource = positionSource,
    atEpochMillis = atEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    tripId = tripId,
    serviceDate = serviceDate,
)

private fun OngoingJourneySightingEntity.toStored() = StoredVehicleSighting(
    operatorId = operatorId,
    vehicleNumber = vehicleNumber,
    mode = mode,
    routeId = routeId,
    routeName = routeName,
    directionId = directionId,
    latitude = latitude,
    longitude = longitude,
    positionSource = positionSource,
    atEpochMillis = atEpochMillis,
    currentStopId = currentStopId,
    nextStopId = nextStopId,
    tripId = tripId,
    serviceDate = serviceDate,
)
