package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.TrackedMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ModeStopCatalogRequest(
    val mode: TrackedMode,
    val forceRefresh: Boolean,
)

class FakeModeStopCatalogRepository(
    initialCatalogs: List<ModeStopCatalog> = emptyList(),
) : ModeStopCatalogRepository {
    private val catalogsFlow = MutableStateFlow(initialCatalogs)

    var catalogFailure: Throwable? = null
    var refreshFailure: Throwable? = null

    private val _catalogRequests = mutableListOf<ModeStopCatalogRequest>()
    val catalogRequests: List<ModeStopCatalogRequest>
        get() = _catalogRequests.toList()

    private val _refreshAllCalls = mutableListOf<Boolean>()
    val refreshAllCalls: List<Boolean>
        get() = _refreshAllCalls.toList()

    fun setCatalogs(catalogs: List<ModeStopCatalog>) {
        catalogsFlow.value = catalogs
    }

    override fun observeModeStopCatalogs(): Flow<List<ModeStopCatalog>> = catalogsFlow.asStateFlow()

    override suspend fun getModeStopCatalog(
        mode: TrackedMode,
        forceRefresh: Boolean,
    ): Result<ModeStopCatalog> {
        _catalogRequests += ModeStopCatalogRequest(mode = mode, forceRefresh = forceRefresh)
        val failure = catalogFailure
        val catalog = catalogsFlow.value.firstOrNull { it.mode == mode }
        return when {
            failure != null -> Result.failure(failure)
            catalog != null -> Result.success(catalog)
            else -> Result.failure(NoSuchElementException("No Mode Stop Catalog configured for $mode."))
        }
    }

    override suspend fun refreshAllModeStopCatalogs(forceRefresh: Boolean): Result<List<ModeStopCatalog>> {
        _refreshAllCalls += forceRefresh
        val failure = refreshFailure
        return if (failure != null) {
            Result.failure(failure)
        } else {
            Result.success(catalogsFlow.value)
        }
    }
}
