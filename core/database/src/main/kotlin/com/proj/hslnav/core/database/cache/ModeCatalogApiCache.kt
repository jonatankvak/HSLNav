package com.proj.hslnav.core.database.cache

import kotlinx.coroutines.flow.Flow

interface ModeCatalogApiCache {
    fun observeModeCatalogLocations(): Flow<Map<String, List<CachedModeCatalogLocation>>>

    suspend fun getModeCatalogLocations(catalogMode: String): List<CachedModeCatalogLocation>

    suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<CachedModeCatalogLocation>,
    )
}
