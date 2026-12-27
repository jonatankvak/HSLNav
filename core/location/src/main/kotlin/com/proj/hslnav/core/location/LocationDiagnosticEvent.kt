package com.proj.hslnav.core.location

/**
 * Low-level location events for on-device field debugging (`JON-66`), including readings the app
 * rejects before turning them into a [LocationState.Fix].
 */
sealed interface LocationDiagnosticEvent {
    val recordedAtEpochMillis: Long

    data class Reading(
        override val recordedAtEpochMillis: Long,
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float?,
        val fixTimestampMillis: Long,
        val isMock: Boolean,
        val hasPrecisePermission: Boolean,
        val accepted: Boolean,
        val rejectReason: String?,
    ) : LocationDiagnosticEvent

    data class Status(
        override val recordedAtEpochMillis: Long,
        val kind: String,
        val detail: String? = null,
    ) : LocationDiagnosticEvent
}
