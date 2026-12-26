package com.proj.hslnav.core.database.ongoing.internal

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "ongoing_journeys")
internal data class OngoingJourneyEntity(
    @PrimaryKey val id: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long?,
    val outcome: String?,
)

@Entity(
    tableName = "ongoing_journey_fixes",
    foreignKeys = [
        ForeignKey(
            entity = OngoingJourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["journeyId"])],
)
internal data class OngoingJourneyFixEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val atEpochMillis: Long,
    val isFake: Boolean,
)

@Entity(
    tableName = "ongoing_journey_sightings",
    foreignKeys = [
        ForeignKey(
            entity = OngoingJourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["journeyId"])],
)
internal data class OngoingJourneySightingEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val operatorId: Int,
    val vehicleNumber: Int,
    val mode: String,
    val routeId: String,
    val routeName: String,
    val directionId: Int,
    val latitude: Double,
    val longitude: Double,
    val positionSource: String,
    val atEpochMillis: Long,
    val currentStopId: String?,
    val nextStopId: String?,
    val tripId: String?,
    val serviceDate: String?,
)

@Entity(
    tableName = "ongoing_journey_trips",
    primaryKeys = ["journeyId", "tripId", "serviceDate"],
    foreignKeys = [
        ForeignKey(
            entity = OngoingJourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class OngoingJourneyTripEntity(
    val journeyId: String,
    val tripId: String,
    val serviceDate: String,
    val stops: String,
)

@Entity(
    tableName = "ongoing_journey_offline_periods",
    foreignKeys = [
        ForeignKey(
            entity = OngoingJourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["journeyId"])],
)
internal data class OngoingJourneyOfflinePeriodEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
)

@Entity(
    tableName = "ongoing_journey_answers",
    foreignKeys = [
        ForeignKey(
            entity = OngoingJourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["journeyId"])],
)
internal data class OngoingJourneyAnswerEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val rideStartedAtEpochMillis: Long,
    val offeredVehiclesCsv: String,
    val chosenVehicle: String?,
)
