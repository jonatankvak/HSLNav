package com.proj.hslnav.core.data.recording

import com.proj.hslnav.core.data.rides.RideMatches
import com.proj.hslnav.core.location.LocationDiagnosticEvent
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.network.NetworkFailure

internal fun LocationDiagnosticEvent.toRecordingEvent(): FieldRecordingEvent = when (this) {
    is LocationDiagnosticEvent.Reading -> FieldRecordingEvent.LocationRaw(
        ts = recordedAtEpochMillis,
        lat = latitude.takeIf(Double::isFinite),
        lon = longitude.takeIf(Double::isFinite),
        accuracyM = accuracyMeters?.takeIf(Float::isFinite),
        fixAtMs = fixTimestampMillis,
        isMock = isMock,
        precise = hasPrecisePermission,
        accepted = accepted,
        rejectReason = rejectReason,
    )
    is LocationDiagnosticEvent.Status -> FieldRecordingEvent.LocationStatus(
        ts = recordedAtEpochMillis,
        kind = kind,
        detail = sanitizeDiagnosticDetail(detail),
    )
}

internal fun VehicleTrip.toRecordedStops(): List<RecordedTripStop> = stops.map { stop ->
    RecordedTripStop(
        id = stop.location.id,
        name = stop.location.name,
        lat = stop.location.position.latitude,
        lon = stop.location.position.longitude,
        kind = stop.location.kind.name,
        modes = stop.location.modes.map { it.name },
        parentId = stop.parentStation?.id,
        parentName = stop.parentStation?.name,
        parentLat = stop.parentStation?.position?.latitude,
        parentLon = stop.parentStation?.position?.longitude,
        parentModes = stop.parentStation?.modes?.map { it.name },
    )
}

internal fun RideMatches.toRecordedEvent(
    ts: Long,
    journeyId: String,
    phase: String,
    fixCount: Int,
    sightingCount: Int,
    offlinePeriodCount: Int,
    elapsedMs: Long,
): FieldRecordingEvent.RideMatch = FieldRecordingEvent.RideMatch(
    ts = ts,
    journeyId = journeyId,
    phase = phase,
    fixCount = fixCount,
    sightingCount = sightingCount,
    offlinePeriodCount = offlinePeriodCount,
    elapsedMs = elapsedMs,
    rides = rides.map { matched ->
        RecordedMatchedRide(
            status = matched.status.name,
            undecided = matched.isUndecided,
            options = matched.options.map { option ->
                RecordedRideOption(
                    op = option.vehicle?.id?.operatorId,
                    veh = option.vehicle?.id?.vehicleNumber,
                    mode = option.vehicle?.mode?.name,
                    routeName = option.vehicle?.routeName,
                    tripId = option.vehicle?.tripId,
                    boardingStopId = option.boardingStop.stop.location.id,
                    boardingStopName = option.boardingStop.stop.location.name,
                    exitStopId = option.exitStop.stop.location.id,
                    exitStopName = option.exitStop.stop.location.name,
                    stopCount = option.stops.size,
                )
            },
        )
    },
    rejected = rejected.map { dropped ->
        RecordedRejectedRide(
            op = dropped.vehicle?.id?.operatorId,
            veh = dropped.vehicle?.id?.vehicleNumber,
            mode = dropped.vehicle?.mode?.name,
            routeName = dropped.vehicle?.routeName,
            reason = dropped.reason.name,
            startedAtMs = dropped.startedAtEpochMillis,
            endedAtMs = dropped.endedAtEpochMillis,
        )
    },
    follow = vehiclesToFollow.map { "${it.operatorId}/${it.vehicleNumber}" },
)

internal fun NetworkFailure.diagnosticSummary(): String = when (this) {
    is NetworkFailure.Configuration -> "configuration:${sanitizeDiagnosticDetail(message).orEmpty()}"
    is NetworkFailure.Http -> "http:$statusCode${retryAfterSeconds?.let { ":retryAfter=${it}s" }.orEmpty()}"
    is NetworkFailure.GraphQl -> "graphql:${sanitizeDiagnosticDetail(message).orEmpty()}"
    is NetworkFailure.InvalidPayload -> "invalid_payload:${sanitizeDiagnosticDetail(message).orEmpty()}"
    is NetworkFailure.Transport -> "transport:${cause?.javaClass?.simpleName ?: "io"}:${sanitizeDiagnosticDetail(
        cause?.message ?: message,
    ).orEmpty()}"
}
