package com.proj.hslnav.core.data.recording

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One JSONL line in a field recording file. Every event carries [ts] (Unix epoch ms) and a stable
 * `type` discriminator so recordings can be read as a timeline and replayed through `RideMatcher`.
 */
@Serializable
sealed interface FieldRecordingEvent {
    val ts: Long

    @Serializable
    @SerialName("app_start")
    data class AppStart(
        override val ts: Long,
        val sessionId: String,
        val versionName: String,
        val versionCode: Int,
        val isDebug: Boolean,
        val sdkInt: Int,
        val device: String,
        val lastExitReason: String? = null,
        val lastExitDescription: String? = null,
        val lastExitTimestampMs: Long? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("lifecycle")
    data class Lifecycle(
        override val ts: Long,
        val state: String,
        val screen: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("location_raw")
    data class LocationRaw(
        override val ts: Long,
        val lat: Double?,
        val lon: Double?,
        val accuracyM: Float?,
        val fixAtMs: Long,
        val isMock: Boolean,
        val precise: Boolean,
        val accepted: Boolean,
        val rejectReason: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("location_status")
    data class LocationStatus(
        override val ts: Long,
        val kind: String,
        val detail: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("vehicle_position")
    data class VehiclePosition(
        override val ts: Long,
        val op: Int,
        val veh: Int,
        val mode: String,
        val routeId: String,
        val routeName: String,
        val dir: Int,
        val lat: Double,
        val lon: Double,
        val src: String,
        val posAtMs: Long,
        val curStopId: String? = null,
        val nextStopId: String? = null,
        val tripId: String? = null,
        val serviceDate: String? = null,
        val startTime: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("trip_lookup")
    data class TripLookup(
        override val ts: Long,
        val routeId: String,
        val dir: Int,
        val startTime: String,
        val serviceDate: String,
        val outcome: String,
        val tripId: String? = null,
        val stops: List<RecordedTripStop>? = null,
        val error: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("vehicle_feed")
    data class VehicleFeed(
        override val ts: Long,
        val event: String,
        val detail: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("offline_period")
    data class OfflinePeriod(
        override val ts: Long,
        val journeyId: String,
        val isOffline: Boolean,
        val startedAtMs: Long? = null,
        val endedAtMs: Long? = null,
        val periodCount: Int = 0,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("request_result")
    data class RequestResult(
        override val ts: Long,
        val api: String,
        val outcome: String,
        val target: String? = null,
        val itemCount: Int? = null,
        val cause: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("ride_match")
    data class RideMatch(
        override val ts: Long,
        val journeyId: String,
        val phase: String,
        val fixCount: Int,
        val sightingCount: Int,
        val offlinePeriodCount: Int,
        val elapsedMs: Long,
        val rides: List<RecordedMatchedRide>,
        val rejected: List<RecordedRejectedRide>,
        val follow: List<String>,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("ongoing_event")
    data class OngoingEvent(
        override val ts: Long,
        val journeyId: String,
        val action: String,
        val phase: String? = null,
        val detail: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("mark")
    data class ProblemMark(
        override val ts: Long,
        val screen: String,
        val note: String? = null,
        val ongoingJourneyId: String? = null,
        val ongoingPhase: String? = null,
    ) : FieldRecordingEvent

    @Serializable
    @SerialName("crash")
    data class Crash(
        override val ts: Long,
        val thread: String,
        val exceptionClass: String,
        val message: String? = null,
        val stackTrace: List<String>,
    ) : FieldRecordingEvent
}

@Serializable
data class RecordedTripStop(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val kind: String,
    val modes: List<String>,
    val parentId: String? = null,
    val parentName: String? = null,
    val parentLat: Double? = null,
    val parentLon: Double? = null,
    val parentModes: List<String>? = null,
)

@Serializable
data class RecordedMatchedRide(
    val status: String,
    val undecided: Boolean,
    val options: List<RecordedRideOption>,
)

@Serializable
data class RecordedRideOption(
    val op: Int? = null,
    val veh: Int? = null,
    val mode: String? = null,
    val routeName: String? = null,
    val tripId: String? = null,
    val boardingStopId: String,
    val boardingStopName: String,
    val exitStopId: String,
    val exitStopName: String,
    val stopCount: Int,
)

@Serializable
data class RecordedRejectedRide(
    val op: Int? = null,
    val veh: Int? = null,
    val mode: String? = null,
    val routeName: String? = null,
    val reason: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
)

/** Strips subscription keys and query tokens from diagnostic error strings so keys are never logged. */
fun sanitizeDiagnosticDetail(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return raw
        .replace(API_KEY_PARAM_REGEX, "$1=[REDACTED]")
        .replace(BEARER_REGEX, "Bearer [REDACTED]")
        .take(MAX_DETAIL_LENGTH)
}

private val API_KEY_PARAM_REGEX =
    Regex(
        """(digitransit-subscription-key|subscription-key|api[_-]?key|token)["']?\s*[:=]\s*["']?[^\s&;,"']+""",
        RegexOption.IGNORE_CASE,
    )
private val BEARER_REGEX = Regex("""Bearer\s+\S+""", RegexOption.IGNORE_CASE)
private const val MAX_DETAIL_LENGTH = 500
