package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.TrackedMode
import kotlinx.coroutines.flow.Flow

interface ModeStopCatalogRepository {
    fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>>

    suspend fun getModeStopCatalog(
        mode: TrackedMode,
        forceRefresh: Boolean = false,
    ): Result<ModeStopCatalog>

    suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean = false): Result<List<ModeStopCatalog>>
}
