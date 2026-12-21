package com.proj.hslnav.core.database.cache

data class CachedModeCatalogLocation(
    val catalogMode: String,
    val locationId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val kind: String,
    val modes: Set<String>,
    val updatedAtEpochMillis: Long,
)
