package com.proj.hslnav.core.database.ongoing.internal

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.VehicleAnswer

private const val CHOICE_SEPARATOR = ","

/** Answers saved by older app versions do not have it: they list only the vehicles the player saw. */
private const val VEHICLE_SEPARATOR = "+"
private const val VEHICLE_NUMBER_SEPARATOR = '/'

internal fun VehicleAnswer.toEntity(journeyId: String) = OngoingJourneyAnswerEntity(
    journeyId = journeyId,
    rideStartedAtEpochMillis = rideStartedAtEpochMillis,
    offeredVehiclesCsv = offered.joinToString(CHOICE_SEPARATOR, transform = ::encodeVehicleIds),
    chosenVehicle = encodeVehicleIds(chosen).ifEmpty { null },
)

internal fun OngoingJourneyAnswerEntity.toDomain() = VehicleAnswer(
    rideStartedAtEpochMillis = rideStartedAtEpochMillis,
    offered = offeredVehiclesCsv.split(CHOICE_SEPARATOR).filter(String::isNotBlank).map(::decodeVehicleIds),
    chosen = chosenVehicle?.let(::decodeVehicleIds).orEmpty(),
)

private fun encodeVehicleIds(ids: List<LiveVehicleId>): String =
    ids.joinToString(VEHICLE_SEPARATOR) { "${it.operatorId}$VEHICLE_NUMBER_SEPARATOR${it.vehicleNumber}" }

private fun decodeVehicleIds(text: String): List<LiveVehicleId> = text.split(VEHICLE_SEPARATOR).map {
    LiveVehicleId(
        operatorId = it.substringBefore(VEHICLE_NUMBER_SEPARATOR, missingDelimiterValue = "").toInt(),
        vehicleNumber = it.substringAfter(VEHICLE_NUMBER_SEPARATOR, missingDelimiterValue = "").toInt(),
    )
}
