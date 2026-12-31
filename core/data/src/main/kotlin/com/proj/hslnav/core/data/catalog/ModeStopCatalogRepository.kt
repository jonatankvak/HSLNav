package com.proj.hslnav.core.data.catalog

import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.TrackedMode
import kotlinx.coroutines.flow.Flow

/** Keeps the **Mode Stop Catalogs** up to date by itself, so nobody has to ask for a refresh. */
internal interface ModeStopCatalogRepository {
    /**
     * One catalog for every [TrackedMode], from the **API Cache** at any age or else the **Bundled
     * Fallback**. The first collector starts [refreshIfStale] in the background and does not wait for it.
     * New catalogs arrive here.
     */
    fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>>

    /**
     * Replaces the catalogs that are not fresh, or all of them with [forceRefresh]. Only one refresh runs
     * at a time. A catalog that cannot be refreshed stays as it is.
     */
    suspend fun refreshIfStale(forceRefresh: Boolean = false)
}
