package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.network.geoPointOrNull
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val MODE_LEVEL = 6
private const val OPERATOR_LEVEL = 7
private const val VEHICLE_LEVEL = 8
private const val NEXT_STOP_LEVEL = 13
private const val END_OF_LINE = "EOL"
private const val BASE_ROUTE_ID_LENGTH = 4
private val helsinkiZone: ZoneId = ZoneId.of("Europe/Helsinki")

// Metro reports stop IDs as numbers, the other modes as strings.
private val hfpJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

@Serializable
private data class HfpMessage(@SerialName("VP") val position: HfpPosition)

@Serializable
private data class HfpPosition(
    @SerialName("desi") val routeName: String,
    @SerialName("route") val routeId: String,
    @SerialName("dir") val direction: Int,
    @SerialName("oday") val operatingDay: String,
    @SerialName("start") val startTime: String,
    @SerialName("tst") val recordedAt: String,
    @SerialName("lat") val latitude: Double? = null,
    @SerialName("long") val longitude: Double? = null,
    @SerialName("loc") val source: String? = null,
    @SerialName("stop") val currentStop: String? = null,
)

/** Returns null for messages that are malformed or carry no usable position. */
internal fun parseHfpPosition(topic: String, payload: String): NetworkVehiclePosition? = try {
    val levels = topic.split('/')
    require(levels.size > NEXT_STOP_LEVEL) { "The topic is too short." }
    val operatorId = levels[OPERATOR_LEVEL].toInt()
    val vehicleNumber = levels[VEHICLE_LEVEL].toInt()
    require(operatorId >= 0) { "Operator ID must be non-negative." }
    require(vehicleNumber >= 0) { "Vehicle number must be non-negative." }
    val message = hfpJson.decodeFromString<HfpMessage>(payload).position
    require(message.routeName.isNotBlank()) { "Route name must not be blank." }
    require(message.routeId.isNotBlank()) { "Route ID must not be blank." }
    val source = message.source.toPositionSource()
    val position = geoPointOrNull(message.latitude, message.longitude)
    if (source == null || position == null) {
        null
    } else {
        val recordedAt = Instant.parse(message.recordedAt)
        NetworkVehiclePosition(
            // The payload names the operator running the trip, which can differ from the vehicle's owner.
            vehicleId = LiveVehicleId(operatorId, vehicleNumber),
            mode = levels[MODE_LEVEL].toTransitMode(),
            routeName = message.routeName,
            tripKey = message.toTripKey(recordedAt),
            position = position,
            source = source,
            recordedAtEpochMillis = recordedAt.toEpochMilli(),
            currentStopId = message.currentStop.toStopId(),
            nextStopId = levels[NEXT_STOP_LEVEL].toStopId(),
        )
    }
} catch (_: IllegalArgumentException) {
    // Includes SerializationException and NumberFormatException.
    null
} catch (_: DateTimeException) {
    null
} catch (_: ArithmeticException) {
    null
}

private fun HfpPosition.toTripKey(recordedAt: Instant): NetworkTripKey {
    require(direction in 1..2) { "Direction must be 1 or 2." }
    val serviceDate = LocalDate.parse(operatingDay)
    return NetworkTripKey(
        routeId = "HSL:${routeId.withoutVariant()}",
        directionId = direction - 1,
        serviceDate = serviceDate,
        departureSeconds = departureSeconds(serviceDate, LocalTime.parse(startTime), recordedAt),
    )
}

/**
 * The feed adds a variant to some route IDs, and the routing API does not know those. Usually it is
 * one digit, so `1001H` can appear as `1001H6`. Tram `100H` is the only route whose base ID ends in
 * a letter, and it gets a letter and a digit, such as `100HA3`. Metro `31M2` is a base ID.
 */
private fun String.withoutVariant(): String = when {
    length <= BASE_ROUTE_ID_LENGTH -> this
    this[BASE_ROUTE_ID_LENGTH - 1].isLetter() -> take(BASE_ROUTE_ID_LENGTH)
    last().isDigit() -> dropLast(1)
    else -> this
}

/**
 * Seconds from the start of the operating day. An operating day runs past midnight, but the feed
 * writes 00:30 for both ends of it. The one closest to the time of the message is meant.
 */
private fun departureSeconds(operatingDay: LocalDate, start: LocalTime, recordedAt: Instant): Int {
    val sameDay = operatingDay.atTime(start)
    val nextDay = sameDay.plusDays(1)
    val now = LocalDateTime.ofInstant(recordedAt, helsinkiZone)
    val isAfterMidnight = Duration.between(nextDay, now).abs() < Duration.between(sameDay, now).abs()
    return start.toSecondOfDay() + if (isAfterMidnight) Duration.ofDays(1).seconds.toInt() else 0
}

private fun String?.toStopId(): String? =
    takeUnless { it.isNullOrBlank() || it == END_OF_LINE }?.let { "HSL:$it" }

private fun String?.toPositionSource(): VehiclePositionSource? = when (this) {
    "GPS" -> VehiclePositionSource.GPS
    "ODO" -> VehiclePositionSource.ODOMETER
    "DR" -> VehiclePositionSource.DEAD_RECKONING
    "MAN" -> VehiclePositionSource.MANUAL
    else -> null
}

private fun String.toTransitMode(): TransitMode = when (this) {
    "bus", "ubus", "robot" -> TransitMode.BUS
    "tram" -> TransitMode.TRAM
    "metro" -> TransitMode.METRO
    "train" -> TransitMode.COMMUTER_RAIL
    "ferry" -> TransitMode.FERRY
    else -> TransitMode.OTHER
}
