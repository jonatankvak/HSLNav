package com.proj.hslnav.core.location

import com.proj.hslnav.core.location.internal.DefaultLocationRepository
import com.proj.hslnav.core.location.internal.LocationAccess
import com.proj.hslnav.core.location.internal.LocationAccessMonitor
import com.proj.hslnav.core.location.internal.LocationClient
import com.proj.hslnav.core.location.internal.LocationClientException
import com.proj.hslnav.core.location.internal.LocationPermission
import com.proj.hslnav.core.location.internal.LocationUpdate
import com.proj.hslnav.core.model.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLocationRepositoryTest {
    private val accessMonitor = FakeLocationAccessMonitor()
    private val client = FakeLocationClient()
    private val repository = DefaultLocationRepository(accessMonitor, client)
    private val states = mutableListOf<LocationState>()

    @Test
    fun missingPermissionIsReportedWithoutRequestingUpdates() = runTest {
        accessMonitor.permission = LocationPermission.NONE
        accessMonitor.setProviderEnabled(false)

        collectStates()

        assertEquals(listOf(LocationState.PermissionRequired), states)
        assertEquals(0, client.requestCount)
    }

    @Test
    fun permissionGrantedWhileCollectingIsPickedUpOnRefresh() = runTest {
        accessMonitor.permission = LocationPermission.NONE
        collectStates()

        accessMonitor.permission = LocationPermission.PRECISE
        repository.refresh()
        runCurrent()

        assertEquals(listOf(LocationState.PermissionRequired, LocationState.Locating), states)
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun approximatePermissionYieldsFixesAndUpgradingToPreciseRestartsTheRequest() = runTest {
        accessMonitor.permission = LocationPermission.APPROXIMATE
        collectStates()
        client.send(reading(accuracyMeters = 2_000f))
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix(accuracyMeters = 2_000f)), states)

        accessMonitor.permission = LocationPermission.PRECISE
        repository.refresh()
        runCurrent()

        assertEquals(2, client.requestCount)
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun providerToggledWhileCollectingStartsAndStopsUpdates() = runTest {
        accessMonitor.setProviderEnabled(false)
        collectStates()
        assertEquals(listOf(LocationState.ProviderDisabled), states)
        assertEquals(0, client.requestCount)

        accessMonitor.setProviderEnabled(true)
        runCurrent()
        assertEquals(LocationState.Locating, states.last())
        assertEquals(1, client.activeRequests)

        accessMonitor.setProviderEnabled(false)
        runCurrent()
        assertEquals(LocationState.ProviderDisabled, states.last())
        assertEquals(0, client.activeRequests)
    }

    @Test
    fun readingsMapPositionAccuracyAndTimestamp() = runTest {
        collectStates()

        client.send(reading(accuracyMeters = 12.5f, timestampMillis = 1_000L))
        client.send(reading(accuracyMeters = 4f, timestampMillis = 6_000L))
        runCurrent()

        assertEquals(
            listOf(
                LocationState.Locating,
                LocationState.Fix(GeoPoint(60.17, 24.94), accuracyMeters = 12.5f, timestampMillis = 1_000L),
                LocationState.Fix(GeoPoint(60.17, 24.94), accuracyMeters = 4f, timestampMillis = 6_000L),
            ),
            states,
        )
    }

    @Test
    fun unusableReadingsAreDropped() = runTest {
        collectStates()

        client.send(reading(accuracyMeters = null))
        client.send(reading().copy(latitude = Double.NaN))
        client.send(reading().copy(longitude = 181.0))
        runCurrent()

        assertEquals(listOf(LocationState.Locating), states)
    }

    @Test
    fun refreshLeavesHealthyUpdatesUndisturbed() = runTest {
        collectStates()
        client.send(reading())
        runCurrent()

        repository.refresh()
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix()), states)
        assertEquals(1, client.requestCount)
    }

    @Test
    fun startSignalAfterFirstFixKeepsTheFix() = runTest {
        collectStates()

        client.send(reading())
        client.send(LocationUpdate.Started)
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix()), states)
    }

    @Test
    fun permissionRevokedMidStreamWaitsForRefresh() = runTest {
        collectStates()
        client.send(reading())
        client.fail(SecurityException("revoked"))
        runCurrent()
        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS * 2)

        assertEquals(listOf(LocationState.Locating, fix(), LocationState.PermissionRequired), states)
        assertEquals(1, client.requestCount)

        repository.refresh()
        runCurrent()
        client.send(LocationUpdate.Started)
        runCurrent()

        assertEquals(LocationState.Locating, states.last())
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun failedTimedRetriesStayQuietUntilUpdatesStart() = runTest {
        collectStates()
        client.fail(playServicesMissing())
        runCurrent()

        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS)
        runCurrent()
        client.fail(playServicesMissing())
        runCurrent()
        assertEquals(2, client.requestCount)
        assertEquals(listOf(LocationState.Locating, LocationState.ProviderDisabled), states)

        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS)
        runCurrent()
        assertEquals(3, client.requestCount)
        assertEquals(LocationState.ProviderDisabled, states.last())

        client.send(LocationUpdate.Started)
        runCurrent()
        assertEquals(
            listOf(LocationState.Locating, LocationState.ProviderDisabled, LocationState.Locating),
            states,
        )
    }

    @Test
    fun refreshRetriesFailedClientImmediately() = runTest {
        collectStates()
        client.fail(playServicesMissing())
        runCurrent()

        repository.refresh()
        runCurrent()

        assertEquals(2, client.requestCount)
        assertEquals(1, client.activeRequests)
        assertEquals(LocationState.ProviderDisabled, states.last())
    }

    @Test
    fun cancellingCollectionStopsUpdatesAndProviderObservation() = runTest {
        val collection = collectStates()
        assertEquals(1, client.activeRequests)
        assertEquals(1, accessMonitor.activeObservers)

        collection.cancel()
        runCurrent()

        assertEquals(0, client.activeRequests)
        assertEquals(0, accessMonitor.activeObservers)
    }

    private fun TestScope.collectStates(): Job {
        val job = backgroundScope.launch { repository.observeLocation().collect(states::add) }
        runCurrent()
        return job
    }

    private fun playServicesMissing() = LocationClientException("Play Services missing")

    private fun reading(accuracyMeters: Float? = 8f, timestampMillis: Long = 1_000L) = LocationUpdate.Reading(
        latitude = 60.17,
        longitude = 24.94,
        accuracyMeters = accuracyMeters,
        timestampMillis = timestampMillis,
    )

    private fun fix(accuracyMeters: Float = 8f) = LocationState.Fix(
        position = GeoPoint(60.17, 24.94),
        accuracyMeters = accuracyMeters,
        timestampMillis = 1_000L,
    )
}

private class FakeLocationAccessMonitor : LocationAccessMonitor {
    private val providerEnabled = MutableStateFlow(true)
    var permission = LocationPermission.PRECISE
    var activeObservers = 0
        private set

    override val providerChanges: Flow<Unit> = flow {
        activeObservers += 1
        emitAll(providerEnabled.map { })
    }.onCompletion { activeObservers -= 1 }

    override fun currentAccess() = LocationAccess(permission, providerEnabled.value)

    fun setProviderEnabled(enabled: Boolean) {
        providerEnabled.value = enabled
    }
}

private class FakeLocationClient : LocationClient {
    private var updates = Channel<LocationUpdate>(Channel.UNLIMITED)
    var requestCount = 0
        private set
    var activeRequests = 0
        private set

    override fun locationUpdates(): Flow<LocationUpdate> = flow {
        requestCount += 1
        activeRequests += 1
        updates = Channel(Channel.UNLIMITED)
        emitAll(updates.receiveAsFlow())
    }.onCompletion { activeRequests -= 1 }

    fun send(update: LocationUpdate) {
        updates.trySend(update)
    }

    fun fail(cause: Exception) {
        updates.close(cause)
    }
}
