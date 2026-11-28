package com.proj.hslnav.core.database

import kotlinx.coroutines.flow.Flow

interface ModeCatalogLocalDataSource {
    fun observeModeCatalogLocations(): Flow<Map<String, List<DatabaseModeCatalogLocation>>>

    suspend fun getModeCatalogLocations(catalogMode: String): List<DatabaseModeCatalogLocation>

    suspend fun replaceModeCatalog(
        catalogMode: String,
        locations: List<DatabaseModeCatalogLocation>,
    )
}
