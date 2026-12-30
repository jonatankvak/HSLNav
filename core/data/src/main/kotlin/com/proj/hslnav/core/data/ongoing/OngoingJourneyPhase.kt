package com.proj.hslnav.core.data.ongoing

import com.proj.hslnav.core.model.RejectedRide

/** Where an **Ongoing Journey** is on its way to a result, with everything that is known only there. */
sealed interface OngoingJourneyPhase {
    /** The open ones in travel order, see [OngoingJourney.activeQuestion]. */
    val questions: List<VehicleQuestion>

    data class Tracking(
        override val questions: List<VehicleQuestion> = emptyList(),
    ) : OngoingJourneyPhase

    /** Finished, but its **Rides** are not verified or rejected yet. */
    sealed interface Settling : OngoingJourneyPhase {
        val finishedAtEpochMillis: Long
    }

    /** The **Rides** are being checked. A **Pending Ride** waits here for the internet. */
    data class Verifying(
        override val finishedAtEpochMillis: Long,
        override val questions: List<VehicleQuestion> = emptyList(),
    ) : Settling

    /** The [questions] should be answered before the reveal. There is always at least one. */
    data class Asking(
        override val finishedAtEpochMillis: Long,
        val activeQuestion: VehicleQuestion,
        val earlierQuestions: List<VehicleQuestion> = emptyList(),
    ) : Settling {
        override val questions: List<VehicleQuestion> get() = earlierQuestions + activeQuestion
    }

    /** Over. The player has not seen the result yet. */
    sealed interface Ended : OngoingJourneyPhase {
        val finishedAtEpochMillis: Long

        /** The **Rides** that do not count, see [droppedRideNotes]. */
        val rejected: List<RejectedRide>

        override val questions: List<VehicleQuestion> get() = emptyList()

        /** The **Verified Rides** became the **Journey** [journeyId]. */
        data class Accepted(
            override val finishedAtEpochMillis: Long,
            val journeyId: String,
            override val rejected: List<RejectedRide> = emptyList(),
        ) : Ended

        /** No **Ride** was verified, so no **Journey** was saved. */
        data class NothingVerified(
            override val finishedAtEpochMillis: Long,
            override val rejected: List<RejectedRide> = emptyList(),
        ) : Ended
    }
}

/**
 * The same phase with [questions] as the open ones. Without any, [OngoingJourneyPhase.Asking] has nothing
 * left to wait for and goes back to [OngoingJourneyPhase.Verifying].
 */
fun OngoingJourneyPhase.withQuestions(questions: List<VehicleQuestion>): OngoingJourneyPhase = when (this) {
    is OngoingJourneyPhase.Tracking -> copy(questions = questions)
    is OngoingJourneyPhase.Verifying -> copy(questions = questions)
    is OngoingJourneyPhase.Asking ->
        if (questions.isEmpty()) OngoingJourneyPhase.Verifying(finishedAtEpochMillis) else asking(questions)
    is OngoingJourneyPhase.Ended -> this
}

/** @param questions at least one, in travel order. */
internal fun OngoingJourneyPhase.Settling.asking(questions: List<VehicleQuestion>) = OngoingJourneyPhase.Asking(
    finishedAtEpochMillis = finishedAtEpochMillis,
    activeQuestion = questions.last(),
    earlierQuestions = questions.dropLast(1),
)

/** Diagnostics contain it, so it must not depend on class names, which change in release builds. */
internal val OngoingJourneyPhase.stableName: String
    get() = when (this) {
        is OngoingJourneyPhase.Tracking -> "TRACKING"
        is OngoingJourneyPhase.Verifying -> "VERIFYING"
        is OngoingJourneyPhase.Asking -> "ASKING"
        is OngoingJourneyPhase.Ended -> "ENDED"
    }

/** True for the same journey in the same phase, also when its questions or anything else changed meanwhile. */
fun OngoingJourney?.isInSamePhaseAs(other: OngoingJourney?): Boolean =
    this?.id == other?.id && this?.phase?.stableName == other?.phase?.stableName
