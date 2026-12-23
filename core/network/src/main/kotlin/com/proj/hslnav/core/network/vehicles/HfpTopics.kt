package com.proj.hslnav.core.network.vehicles

import kotlin.math.cos
import kotlin.math.floor

private const val ONGOING_POSITIONS = "/hfp/v2/journey/ongoing/vp"
private const val METERS_PER_LATITUDE_DEGREE = 111_195.0
private const val CELLS_PER_DEGREE = 100

/** The topics to subscribe to. Empty when the area cannot contain HSL vehicles. */
internal fun NetworkVehicleFilter.toHfpTopics(): Set<String> = when (this) {
    is NetworkVehicleFilter.Around -> cellTopics()
    is NetworkVehicleFilter.Vehicle -> {
        val operator = id.operatorId.toString().padStart(4, '0')
        val number = id.vehicleNumber.toString().padStart(5, '0')
        setOf("$ONGOING_POSITIONS/+/$operator/$number/#")
    }
}

/**
 * Covers the area with cells of 0.01 degrees, about 1.1 by 0.55 km in Helsinki. Smaller cells would
 * receive less data but need dozens of topics that change every few seconds on a moving vehicle.
 */
private fun NetworkVehicleFilter.Around.cellTopics(): Set<String> {
    val latitudeMargin = radiusMeters / METERS_PER_LATITUDE_DEGREE
    val longitudeMargin = latitudeMargin / cos(Math.toRadians(latitude))
    val latitudeCells = cellIndex(latitude - latitudeMargin)..cellIndex(latitude + latitudeMargin)
    val longitudeCells = cellIndex(longitude - longitudeMargin)..cellIndex(longitude + longitudeMargin)
    // The feed's digit scheme below only works for positive coordinates, like all of HSL's.
    if (latitudeCells.first < 0 || longitudeCells.first < 0) return emptySet()

    return latitudeCells.flatMapTo(linkedSetOf()) { latitudeCell ->
        longitudeCells.map { longitudeCell ->
            "$ONGOING_POSITIONS/+/+/+/+/+/+/+/+/+/${geohash(latitudeCell, longitudeCell)}/#"
        }
    }
}

private fun cellIndex(degrees: Double): Int = floor(degrees * CELLS_PER_DEGREE).toInt()

/** For example, 60.17 and 24.93 become `60;24/19/73`: whole degrees, then the decimals in pairs. */
private fun geohash(latitudeCell: Int, longitudeCell: Int): String {
    val degrees = "${latitudeCell / CELLS_PER_DEGREE};${longitudeCell / CELLS_PER_DEGREE}"
    val firstDecimals = "${latitudeCell / 10 % 10}${longitudeCell / 10 % 10}"
    val secondDecimals = "${latitudeCell % 10}${longitudeCell % 10}"
    return "$degrees/$firstDecimals/$secondDecimals"
}
