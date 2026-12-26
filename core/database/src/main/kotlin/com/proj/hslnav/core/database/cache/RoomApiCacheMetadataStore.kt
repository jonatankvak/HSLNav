package com.proj.hslnav.core.database.cache

import android.database.SQLException
import com.proj.hslnav.core.database.HslNavDatabaseProvider
import com.proj.hslnav.core.database.cache.internal.ApiCacheMetadataDao
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Singleton
class RoomApiCacheMetadataStore internal constructor(
    private val apiCacheMetadataDao: ApiCacheMetadataDao,
) : ApiCacheMetadataStore {
    @Inject
    constructor(databaseProvider: HslNavDatabaseProvider) : this(databaseProvider.apiCacheMetadataDao())

    override fun observeCacheTimestamps(): Flow<ApiCacheTimestamps> {
        val catalogFlow = apiCacheMetadataDao.observeLatestModeStopCatalogUpdatedAt()
            .isolateSqlFailure("mode stop catalog cache")
        val nearbyFlow = apiCacheMetadataDao.observeLatestNearbyTransitFetchedAt()
            .isolateSqlFailure("nearby transit cache")

        return combine(catalogFlow, nearbyFlow) { catalogOutcome, nearbyOutcome ->
            if (catalogOutcome is QueryOutcome.Failed && nearbyOutcome is QueryOutcome.Failed) {
                throw catalogOutcome.error
            }
            ApiCacheTimestamps(
                modeStopCatalogUpdatedAtEpochMillis = catalogOutcome.timestampOrNull()?.takeIf { it > 0L },
                nearbyTransitFetchedAtEpochMillis = nearbyOutcome.timestampOrNull()?.takeIf { it > 0L },
            )
        }.distinctUntilChanged()
    }

    private fun Flow<Long?>.isolateSqlFailure(sourceLabel: String): Flow<QueryOutcome> =
        map<Long?, QueryOutcome>(QueryOutcome::Value)
            .catch { error ->
                if (error is SQLException) {
                    logger.log(Level.WARNING, "Reading latest timestamp from $sourceLabel failed", error)
                    emit(QueryOutcome.Failed(error))
                } else {
                    throw error
                }
            }

    private sealed interface QueryOutcome {
        data class Value(val epochMillis: Long?) : QueryOutcome

        data class Failed(val error: SQLException) : QueryOutcome

        fun timestampOrNull(): Long? = (this as? Value)?.epochMillis
    }

    private companion object {
        val logger: Logger = Logger.getLogger("RoomApiCacheMetadataStore")
    }
}
