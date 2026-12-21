package com.proj.hslnav.core.database.cache.internal

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "mode_catalog_locations",
    primaryKeys = ["catalogMode", "locationId"],
    indices = [Index(value = ["catalogMode"])],
)
internal data class ModeCatalogCacheEntity(
    val catalogMode: String,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modesCsv: String,
    val updatedAtEpochMillis: Long,
)
