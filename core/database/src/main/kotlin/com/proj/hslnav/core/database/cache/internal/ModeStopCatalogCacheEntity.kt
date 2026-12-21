package com.proj.hslnav.core.database.cache.internal

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "mode_stop_catalog_locations",
    primaryKeys = ["trackedMode", "locationId"],
    indices = [Index(value = ["trackedMode"])],
)
internal data class ModeStopCatalogCacheEntity(
    val trackedMode: String,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modesCsv: String,
    val updatedAtEpochMillis: Long,
)
