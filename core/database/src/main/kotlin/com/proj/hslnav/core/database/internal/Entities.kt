package com.proj.hslnav.core.database.internal

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "journeys")
internal data class JourneyEntity(
    @PrimaryKey val id: String,
    val title: String,
    val source: String,
    val startedAtEpochMillis: Long,
    val finishedAtEpochMillis: Long,
)

@Entity(
    tableName = "journey_visited_stops",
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
internal data class JourneyVisitedStopEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val sequenceIndex: Int,
    val stopId: String,
    val stopName: String,
    val stopLatitude: Double,
    val stopLongitude: Double,
    val stopKind: String,
    val modesCsv: String,
    val visitedAtEpochMillis: Long,
    val parentStationId: String?,
    val parentStationName: String?,
    val parentStationLatitude: Double?,
    val parentStationLongitude: Double?,
)

@Entity(
    tableName = "journey_path_points",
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
internal data class JourneyPathPointEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val journeyId: String,
    val sequenceIndex: Int,
    val latitude: Double,
    val longitude: Double,
    val recordedAtEpochMillis: Long,
)

internal data class JourneyWithDetails(
    @Embedded val journey: JourneyEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "journeyId",
    )
    val visitedStops: List<JourneyVisitedStopEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "journeyId",
    )
    val pathPoints: List<JourneyPathPointEntity>,
)

@Entity(
    tableName = "mode_catalog_locations",
    primaryKeys = ["catalogMode", "locationId"],
    indices = [Index(value = ["catalogMode"])],
)
internal data class ModeCatalogLocationEntity(
    val catalogMode: String,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modesCsv: String,
    val updatedAtEpochMillis: Long,
)
