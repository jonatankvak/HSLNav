package com.proj.hslnav.fakeride

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode

private val RAUTATIENTORI = GeoPoint(latitude = 60.1712, longitude = 24.9414)

/** Which vehicle to follow. Null fields match every vehicle. */
data class FakeRideRequest(
    val vehicleId: LiveVehicleId? = null,
    val mode: TransitMode? = null,
    val route: String? = null,
    val near: GeoPoint = RAUTATIENTORI,
) {
    fun matches(vehicle: LiveVehicle): Boolean =
        (vehicleId == null || vehicle.id == vehicleId) &&
            (mode == null || vehicle.mode == mode) &&
            (
                route == null ||
                    vehicle.routeName.equals(route, ignoreCase = true) ||
                    vehicle.routeId.removePrefix("HSL:").equals(route, ignoreCase = true)
                )

    companion object {
        /** Reads the text given over adb. Throws [IllegalArgumentException] with a usable message. */
        fun parse(vehicle: String?, mode: String?, route: String?, near: String?) = FakeRideRequest(
            vehicleId = vehicle?.let(::parseVehicleId),
            mode = mode?.let(::parseMode),
            route = route,
            near = near?.let(::parsePosition) ?: RAUTATIENTORI,
        )

        private fun parseVehicleId(text: String): LiveVehicleId {
            val parts = text.split('/')
            require(parts.size == 2) { "vehicle must look like 40/446 (operator/number), not $text" }
            val operatorId = parts[0].toIntOrNull()
            val vehicleNumber = parts[1].toIntOrNull()
            require(operatorId != null && vehicleNumber != null && operatorId >= 0 && vehicleNumber >= 0) {
                "vehicle must look like 40/446 (operator/number), not $text"
            }
            return LiveVehicleId(operatorId = operatorId, vehicleNumber = vehicleNumber)
        }

        private fun parseMode(text: String): TransitMode = when (text.lowercase()) {
            "bus" -> TransitMode.BUS
            "tram" -> TransitMode.TRAM
            "metro" -> TransitMode.METRO
            "train" -> TransitMode.COMMUTER_RAIL
            "ferry" -> TransitMode.FERRY
            else -> throw IllegalArgumentException("mode must be bus, tram, metro, train or ferry, not $text")
        }

        private fun parsePosition(text: String): GeoPoint {
            val parts = text.split(',')
            require(parts.size == 2) { "near must look like 60.1712,24.9414, not $text" }
            val latitude = requireNotNull(parts[0].toDoubleOrNull()) {
                "near must look like 60.1712,24.9414, not $text"
            }
            val longitude = requireNotNull(parts[1].toDoubleOrNull()) {
                "near must look like 60.1712,24.9414, not $text"
            }
            val isInBounds = latitude.isFinite() &&
                longitude.isFinite() &&
                latitude in -90.0..90.0 &&
                longitude in -180.0..180.0
            require(isInBounds) {
                "near must look like 60.1712,24.9414, not $text"
            }
            return GeoPoint(latitude = latitude, longitude = longitude)
        }
    }
}
