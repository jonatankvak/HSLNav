package com.proj.hslnav.core.database.cache

import android.database.SQLException
import com.proj.hslnav.core.database.cache.internal.ApiCacheMetadataDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomApiCacheMetadataStoreTest {
    @Test
    fun combinesCatalogAndNearbyTimestampsAndNormalizesNonPositiveValues() = runTest {
        val dao = FakeApiCacheMetadataDao()
        val store = RoomApiCacheMetadataStore(dao)

        val initial = store.observeCacheTimestamps().first()
        assertNull(initial.modeStopCatalogUpdatedAtEpochMillis)
        assertNull(initial.nearbyTransitFetchedAtEpochMillis)

        dao.catalogUpdatedAt.value = 0L
        dao.nearbyFetchedAt.value = -5L
        val nonPositive = store.observeCacheTimestamps().first()
        assertNull(nonPositive.modeStopCatalogUpdatedAtEpochMillis)
        assertNull(nonPositive.nearbyTransitFetchedAtEpochMillis)

        dao.catalogUpdatedAt.value = 1_798_315_200_000L
        dao.nearbyFetchedAt.value = 1_798_318_800_000L
        assertEquals(
            ApiCacheTimestamps(
                modeStopCatalogUpdatedAtEpochMillis = 1_798_315_200_000L,
                nearbyTransitFetchedAtEpochMillis = 1_798_318_800_000L,
            ),
            store.observeCacheTimestamps().first(),
        )
    }

    @Test
    fun isolatesSqlExceptionInCatalogQueryWithoutDiscardingNearbyTimestamp() = runTest {
        val nearbyTime = 1_798_318_800_000L
        val dao = object : ApiCacheMetadataDao {
            override fun observeLatestModeStopCatalogUpdatedAt(): Flow<Long?> =
                flow { throw SQLException("catalog table unreadable") }

            override fun observeLatestNearbyTransitFetchedAt(): Flow<Long?> = MutableStateFlow(nearbyTime)
        }

        val timestamps = RoomApiCacheMetadataStore(dao).observeCacheTimestamps().first()

        assertNull(timestamps.modeStopCatalogUpdatedAtEpochMillis)
        assertEquals(nearbyTime, timestamps.nearbyTransitFetchedAtEpochMillis)
    }

    @Test
    fun isolatesSqlExceptionInNearbyQueryWithoutDiscardingCatalogTimestamp() = runTest {
        val catalogTime = 1_798_315_200_000L
        val dao = object : ApiCacheMetadataDao {
            override fun observeLatestModeStopCatalogUpdatedAt(): Flow<Long?> = MutableStateFlow(catalogTime)

            override fun observeLatestNearbyTransitFetchedAt(): Flow<Long?> =
                flow { throw SQLException("nearby table unreadable") }
        }

        val timestamps = RoomApiCacheMetadataStore(dao).observeCacheTimestamps().first()

        assertEquals(catalogTime, timestamps.modeStopCatalogUpdatedAtEpochMillis)
        assertNull(timestamps.nearbyTransitFetchedAtEpochMillis)
    }

    @Test
    fun propagatesSqlExceptionWhenBothCacheQueriesFail() = runTest {
        val dao = object : ApiCacheMetadataDao {
            override fun observeLatestModeStopCatalogUpdatedAt(): Flow<Long?> =
                flow { throw SQLException("catalog unreadable") }

            override fun observeLatestNearbyTransitFetchedAt(): Flow<Long?> =
                flow { throw SQLException("nearby unreadable") }
        }

        val failure = runCatching {
            RoomApiCacheMetadataStore(dao).observeCacheTimestamps().first()
        }.exceptionOrNull()

        assertTrue("Expected SQLException, got $failure", failure is SQLException)
    }
}

private class FakeApiCacheMetadataDao : ApiCacheMetadataDao {
    val catalogUpdatedAt = MutableStateFlow<Long?>(null)
    val nearbyFetchedAt = MutableStateFlow<Long?>(null)

    override fun observeLatestModeStopCatalogUpdatedAt(): Flow<Long?> = catalogUpdatedAt

    override fun observeLatestNearbyTransitFetchedAt(): Flow<Long?> = nearbyFetchedAt
}
