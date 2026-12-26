package com.proj.hslnav.core.database.journey.internal

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Vehicle columns are null when the player was not sure which vehicle it was. */
@Entity(
    tableName = "journey_rides",
    foreignKeys = [
        ForeignKey(
            entity = JourneyEntity::class,
            parentColumns = ["id"],
            childColumns = ["journeyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["journeyId"])],
)
internal data class JourneyRideEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val sequenceIndex: Int,
    val mode: String?,
    val routeId: String?,
    val routeName: String?,
    val directionId: Int?,
    val tripId: String?,
    val serviceDate: String?,
    val boardingStopId: String,
    val boardedAtEpochMillis: Long,
    val exitStopId: String,
    val exitedAtEpochMillis: Long,
)
