package com.proj.hslnav.core.database.ongoing.internal

import androidx.room.Embedded
import androidx.room.Relation

/** Room does not promise an order for the lists, so sort them by row where the order matters. */
internal data class OngoingJourneyWithLog(
    @Embedded val journey: OngoingJourneyEntity,
    @Relation(parentColumn = "id", entityColumn = "journeyId")
    val fixes: List<OngoingJourneyFixEntity>,
    @Relation(parentColumn = "id", entityColumn = "journeyId")
    val sightings: List<OngoingJourneySightingEntity>,
    @Relation(parentColumn = "id", entityColumn = "journeyId")
    val trips: List<OngoingJourneyTripEntity>,
    @Relation(parentColumn = "id", entityColumn = "journeyId")
    val offlinePeriods: List<OngoingJourneyOfflinePeriodEntity>,
    @Relation(parentColumn = "id", entityColumn = "journeyId")
    val answers: List<OngoingJourneyAnswerEntity>,
)
