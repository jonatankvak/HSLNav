package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.model.CatalogMode
import com.proj.hslnav.core.model.ModeCatalog
import kotlinx.coroutines.flow.Flow

interface ModeCatalogRepository {
    fun observeModeCatalogs(): Flow<List<ModeCatalog>>

    suspend fun getModeCatalog(
        mode: CatalogMode,
        forceRefresh: Boolean = false,
    ): Result<ModeCatalog>

    suspend fun refreshAllModeCatalogs(forceRefresh: Boolean = false): Result<List<ModeCatalog>>
}
