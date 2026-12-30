package com.proj.hslnav.core.database.cache

import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.TrackedMode
import kotlinx.coroutines.flow.Flow

/** **API Cache** of **Mode Stop Catalogs**. What it returns always has [ModeStopCatalogSource.CACHE]. */
interface ModeStopCatalogApiCache {
    /** Without the **Tracked Modes** that are not cached. */
    fun observeModeStopCatalogs(): Flow<Map<TrackedMode, ModeStopCatalog>>

    /** Null when it is not cached. */
    suspend fun getModeStopCatalog(mode: TrackedMode): ModeStopCatalog?

    /** Leaves the other **Tracked Modes** as they are. */
    suspend fun replaceModeStopCatalog(catalog: ModeStopCatalog)
}
