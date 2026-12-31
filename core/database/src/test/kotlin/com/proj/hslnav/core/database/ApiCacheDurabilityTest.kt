package com.proj.hslnav.core.database

import com.proj.hslnav.core.database.cache.CachedNearbyTransitBucket
import com.proj.hslnav.core.database.cache.NearbyTransitCacheKey
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyPathPoint
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.model.JourneyVisitedStop
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.ModeStopCatalogSource
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TrackedMode
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The two kinds of storage in ADR-0003 share one database, but not their fate. */
class ApiCacheDurabilityTest {
    @get:Rule
    val database = InMemoryDatabaseRule()

    private val kamppi = TransitLocation(
        id = "HSL:1000102",
        name = "Kamppi",
        position = GeoPoint(60.1689, 24.9317),
        kind = TransitLocationKind.STATION,
        modes = setOf(TransitMode.METRO),
    )
    private val catalog = ModeStopCatalog(TrackedMode.METRO, listOf(kamppi), 1_000L, ModeStopCatalogSource.REMOTE)
    private val bucket = CachedNearbyTransitBucket(
        key = NearbyTransitCacheKey(bucketLatE4 = 601_700, bucketLonE4 = 249_380, radiusMeters = 800),
        fetchedAtEpochMillis = 1_000L,
        items = listOf(NearbyTransitItem(kamppi, walkingDistanceMeters = 90)),
    )
    private val journey = Journey(
        id = "journey-1",
        title = "To Kamppi",
        source = JourneySource.LIVE_GPS,
        startedAtEpochMillis = 1_000L,
        finishedAtEpochMillis = 2_000L,
        visitedStops = listOf(
            JourneyVisitedStop(kamppi.id, kamppi.name, kamppi.position, kamppi.kind, kamppi.modes, 1_500L),
        ),
        path = listOf(JourneyPathPoint(kamppi.position, 1_000L)),
    )

    @Test
    fun emptyingTheApiCachesKeepsJourneys() = runTest {
        saveEverything()

        database.modeStopCatalogs.replaceModeStopCatalog(catalog.copy(locations = emptyList()))
        assertNull(database.nearbyTransit.getBucket(bucket.key, Long.MAX_VALUE, accessedAtEpochMillis = 2_000L))

        assertEquals(0, database.rows("mode_stop_catalog_locations").size)
        assertEquals(0, database.rows("nearby_transit_cache_buckets").size)
        assertEquals(0, database.rows("nearby_transit_cache_items").size)
        assertEquals(listOf(journey), database.journeys.getJourneys())
    }

    @Test
    fun resettingJourneysKeepsTheApiCaches() = runTest {
        saveEverything()

        database.journeys.resetAllJourneys()

        assertEquals(listOf(kamppi), database.modeStopCatalogs.getModeStopCatalog(TrackedMode.METRO)?.locations)
        assertEquals(bucket, database.nearbyTransit.getBucket(bucket.key, 0L, accessedAtEpochMillis = 2_000L))
    }

    private suspend fun saveEverything() {
        database.journeys.saveAcceptedJourney(journey)
        database.modeStopCatalogs.replaceModeStopCatalog(catalog)
        database.nearbyTransit.putBucket(bucket, minFetchedAtEpochMillis = 0L, maxBuckets = 25)
    }
}
