package com.proj.hslnav.core.data.attribution

import com.proj.hslnav.core.database.cache.ApiCacheMetadataStore
import com.proj.hslnav.core.database.cache.ApiCacheTimestamps
import com.proj.hslnav.core.model.TransitDataFreshness
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Singleton
class DefaultDataAttributionRepository @Inject constructor(
    private val apiCacheMetadataStore: ApiCacheMetadataStore,
) : DataAttributionRepository {
    override fun observeTransitDataFreshness(): Flow<TransitDataFreshness> =
        apiCacheMetadataStore.observeCacheTimestamps()
            .map(ApiCacheTimestamps::toTransitDataFreshness)
            .distinctUntilChanged()
}

internal fun ApiCacheTimestamps.toTransitDataFreshness(): TransitDataFreshness {
    val catalogTimestamp = modeStopCatalogUpdatedAtEpochMillis?.takeIf { it > 0L }
    val nearbyTimestamp = nearbyTransitFetchedAtEpochMillis?.takeIf { it > 0L }
    val latestTimestamp = listOfNotNull(catalogTimestamp, nearbyTimestamp).maxOrNull()
    return TransitDataFreshness(
        latestTransitDataReceivedAtEpochMillis = latestTimestamp,
        modeStopCatalogReceivedAtEpochMillis = catalogTimestamp,
        nearbyTransitReceivedAtEpochMillis = nearbyTimestamp,
    )
}
