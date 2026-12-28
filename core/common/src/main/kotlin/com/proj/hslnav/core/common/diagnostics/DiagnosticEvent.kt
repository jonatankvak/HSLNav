package com.proj.hslnav.core.common.diagnostics

/**
 * Everything the app may log, listed with its reason in `docs/privacy/diagnostics.md`.
 *
 * The player agreed to exactly this list. Coordinates, stops, routes, vehicles and free text must
 * not be added to it: they need their own purpose and their own consent. Adding any new kind of data
 * means updating the privacy notice and raising `DIAGNOSTICS_NOTICE_VERSION`, which asks the player
 * again.
 */
sealed interface DiagnosticEvent {
    val name: String
    val attributes: Map<String, Any>

    /** Something went wrong, even when the app could continue. */
    val isProblem: Boolean get() = false

    /** @property lastExitReason why Android closed the app the last time, such as `CRASH` or `ANR`. */
    data class AppStarted(val lastExitReason: String?) : DiagnosticEvent {
        override val name get() = "app_started"
        override val attributes get() = attributesOf("last_exit_reason" to lastExitReason)
        override val isProblem get() = lastExitReason in PROBLEM_EXITS
    }

    data class AppVisibility(val isVisible: Boolean) : DiagnosticEvent {
        override val name get() = "app_visibility"
        override val attributes get() = attributesOf("is_visible" to isVisible)
    }

    data class JourneyStarted(val journeyId: String) : DiagnosticEvent {
        override val name get() = "journey_started"
        override val attributes get() = attributesOf("journey_id" to journeyId)
    }

    /** @property isAutomatic false when the player tapped Finish. */
    data class JourneyFinished(val journeyId: String, val isAutomatic: Boolean) : DiagnosticEvent {
        override val name get() = "journey_finished"
        override val attributes get() = attributesOf("journey_id" to journeyId, "is_automatic" to isAutomatic)
    }

    /** How well the phone knows where it is, never where that is. */
    data class LocationQuality(val journeyId: String, val status: String, val accuracy: String?) : DiagnosticEvent {
        override val name get() = "location_quality"
        override val attributes
            get() = attributesOf("journey_id" to journeyId, "status" to status, "accuracy" to accuracy)

        /** Every journey starts with looking for the first location. */
        override val isProblem get() = accuracy == null && status != "LOCATING"
    }

    /**
     * @property rides the status of each matched ride, such as `VERIFIED`.
     * @property modes the kind of vehicle of each matched ride, such as `TRAM`.
     * @property rejected why other travel did not count as a ride.
     */
    data class RidesMatched(
        val journeyId: String,
        val phase: String,
        val rides: List<String>,
        val modes: List<String>,
        val undecidedCount: Int,
        val rejected: List<String>,
        val locationCount: Int,
        val vehiclePositionCount: Int,
        val durationMillis: Long,
    ) : DiagnosticEvent {
        override val name get() = "rides_matched"
        override val attributes
            get() = attributesOf(
                "journey_id" to journeyId,
                "phase" to phase,
                "rides" to rides.joinToString(","),
                "modes" to modes.joinToString(","),
                "undecided_count" to undecidedCount,
                "rejected" to rejected.joinToString(","),
                "location_count" to locationCount,
                "vehicle_position_count" to vehiclePositionCount,
                "duration_ms" to durationMillis,
            )

        /** Matching runs every few seconds, so only a different outcome is worth logging. */
        fun hasSameOutcomeAs(other: RidesMatched?): Boolean =
            this == other?.copy(
                locationCount = locationCount,
                vehiclePositionCount = vehiclePositionCount,
                durationMillis = durationMillis,
            )
    }

    data class JourneyConnection(val journeyId: String, val isOffline: Boolean) : DiagnosticEvent {
        override val name get() = "journey_connection"
        override val attributes get() = attributesOf("journey_id" to journeyId, "is_offline" to isOffline)
        override val isProblem get() = isOffline
    }

    data class QuestionsAsked(val journeyId: String, val count: Int) : DiagnosticEvent {
        override val name get() = "questions_asked"
        override val attributes get() = attributesOf("journey_id" to journeyId, "count" to count)
    }

    data class QuestionAnswered(val journeyId: String, val isSure: Boolean) : DiagnosticEvent {
        override val name get() = "question_answered"
        override val attributes get() = attributesOf("journey_id" to journeyId, "is_sure" to isSure)
    }

    /** @property rideCount zero when nothing could be verified, so no journey was saved. */
    data class JourneyEnded(
        val journeyId: String,
        val rideCount: Int,
        val stopCount: Int,
        val rejected: List<String>,
    ) : DiagnosticEvent {
        override val name get() = "journey_ended"
        override val attributes
            get() = attributesOf(
                "journey_id" to journeyId,
                "ride_count" to rideCount,
                "stop_count" to stopCount,
                "rejected" to rejected.joinToString(","),
            )
        override val isProblem get() = rideCount == 0
    }

    data class VehicleFeed(val isConnected: Boolean, val cause: String?) : DiagnosticEvent {
        override val name get() = "vehicle_feed"
        override val attributes get() = attributesOf("is_connected" to isConnected, "cause" to cause)
        override val isProblem get() = !isConnected
    }

    data class TripLookupFailed(val outcome: String, val cause: String?) : DiagnosticEvent {
        override val name get() = "trip_lookup_failed"
        override val attributes get() = attributesOf("outcome" to outcome, "cause" to cause)
        override val isProblem get() = true
    }

    /** @property outcome what the player got instead, such as `fallback_bundled`, or `failed`. */
    data class TransitDataProblem(val api: String, val outcome: String, val cause: String) : DiagnosticEvent {
        override val name get() = "transit_data_problem"
        override val attributes get() = attributesOf("api" to api, "outcome" to outcome, "cause" to cause)
        override val isProblem get() = true
    }

    /** The player tapped the button that marks a problem. */
    data class ProblemMarked(val journeyId: String?, val phase: String?) : DiagnosticEvent {
        override val name get() = "problem_marked"
        override val attributes get() = attributesOf("journey_id" to journeyId, "phase" to phase)
        override val isProblem get() = true
    }
}

private val PROBLEM_EXITS = setOf("ANR", "CRASH", "CRASH_NATIVE", "EXCESSIVE_RESOURCE_USAGE", "INITIALIZATION_FAILURE")

private fun attributesOf(vararg pairs: Pair<String, Any?>): Map<String, Any> =
    pairs.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
