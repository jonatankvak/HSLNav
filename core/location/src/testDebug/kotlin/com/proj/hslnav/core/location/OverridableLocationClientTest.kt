package com.proj.hslnav.core.location

import com.proj.hslnav.core.location.internal.LocationClient
import com.proj.hslnav.core.location.internal.LocationClientEvent
import com.proj.hslnav.core.location.internal.OverridableLocationClient
import com.proj.hslnav.core.model.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OverridableLocationClientTest {
    private val realClient = SingleReadingClient()
    private val fakeLocation = FakeLocationOverride()

    @Test
    fun fakeFixesReplaceTheRealLocationUntilCleared() = runTest {
        val readings = mutableListOf<LocationClientEvent.Reading>()
        backgroundScope.launch {
            OverridableLocationClient(realClient, fakeLocation).locationUpdates()
                .collect { readings += it as LocationClientEvent.Reading }
        }
        runCurrent()
        assertEquals(listOf(REAL_LATITUDE), readings.map { it.latitude })
        assertEquals(listOf(false), readings.map { it.isMock })

        fakeLocation.set(fix(60.1))
        runCurrent()
        assertEquals("real updates stop", 0, realClient.activeRequests)
        fakeLocation.set(fix(60.2))
        runCurrent()
        fakeLocation.clear()
        runCurrent()

        assertEquals(listOf(REAL_LATITUDE, 60.1, 60.2, REAL_LATITUDE), readings.map { it.latitude })
        assertEquals(listOf(false, true, true, false), readings.map { it.isMock })
        assertEquals(1, realClient.activeRequests)
    }

    private fun fix(latitude: Double) = LocationState.Fix(GeoPoint(latitude, 24.9), 10f, timestampMillis = 1)
}

private const val REAL_LATITUDE = 37.4

private class SingleReadingClient : LocationClient {
    var activeRequests = 0
        private set

    override fun locationUpdates(): Flow<LocationClientEvent> = flow {
        activeRequests += 1
        emit(LocationClientEvent.Reading(REAL_LATITUDE, -122.0, accuracyMeters = 5f, timestampMillis = 1))
        awaitCancellation()
    }.onCompletion { activeRequests -= 1 }
}
