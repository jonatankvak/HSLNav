package com.proj.hslnav.core.database.ongoing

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

private const val CHOICE_SEPARATOR = ","

/** Answers saved by older app versions do not have it: they list only the vehicles the player saw. */
private const val VEHICLE_SEPARATOR = "+"

@Singleton
class RoomOngoingJourneyStore @Inject internal constructor(
    private val dao: OngoingJourneyDao,
    private val logDao: OngoingJourneyLogDao,
) : OngoingJourneyStore {
    override suspend fun load(): StoredOngoingJourney? = dao.getJourney()?.let { saved ->
        StoredOngoingJourney(
            info = StoredOngoingJourneyInfo(
                id = saved.journey.id,
                startedAtEpochMillis = saved.journey.startedAtEpochMillis,
                finishedAtEpochMillis = saved.journey.finishedAtEpochMillis,
                outcome = saved.journey.outcome,
            ),
            fixes = saved.fixes.sortedBy { it.rowId }.map(OngoingJourneyFixEntity::toStored),
            sightings = saved.sightings.sortedBy { it.rowId }.map(OngoingJourneySightingEntity::toStored),
            trips = saved.trips.map { StoredVehicleTrip(it.tripId, it.serviceDate, it.stops) },
            offlinePeriods = saved.offlinePeriods.sortedBy { it.rowId }
                .map { StoredOfflinePeriod(it.startedAtEpochMillis, it.endedAtEpochMillis) },
            answers = saved.answers.sortedBy { it.rowId }.map { answer ->
                StoredVehicleAnswer(
                    rideStartedAtEpochMillis = answer.rideStartedAtEpochMillis,
                    offeredVehicles = answer.offeredVehiclesCsv
                        .split(CHOICE_SEPARATOR)
                        .filter(String::isNotBlank)
                        .map { it.split(VEHICLE_SEPARATOR) },
                    chosenVehicles = answer.chosenVehicle?.split(VEHICLE_SEPARATOR).orEmpty(),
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
            offeredVehiclesCsv = answer.offeredVehicles
                .joinToString(CHOICE_SEPARATOR) { it.joinToString(VEHICLE_SEPARATOR) },
            chosenVehicle = answer.chosenVehicles.joinToString(VEHICLE_SEPARATOR).ifEmpty { null },
        ),
    )

    override suspend fun deleteVehicles(journeyId: String) = logDao.deleteVehicles(journeyId)

    override suspend fun delete(journeyId: String) = dao.deleteJourney(journeyId)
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
