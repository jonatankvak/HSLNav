package com.proj.hslnav.core.location

import com.proj.hslnav.core.location.internal.DefaultLocationRepository
import com.proj.hslnav.core.location.internal.LocationAccessChecker
import com.proj.hslnav.core.location.internal.LocationClient
import com.proj.hslnav.core.location.internal.LocationClientEvent
import com.proj.hslnav.core.location.internal.LocationClientException
import com.proj.hslnav.core.location.internal.MockLocationPolicy
import com.proj.hslnav.core.model.GeoPoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLocationRepositoryTest {
    private val accessChecker = FakeLocationAccessChecker()
    private val client = FakeLocationClient()
    private var allowMockLocations = false
    private val states = mutableListOf<LocationState>()

    @Test
    fun missingPermissionIsReportedWithoutRequestingUpdates() = runTest {
        accessChecker.permissionGranted = false
        accessChecker.locationEnabled = false

        val repository = repository()
        collectStates(repository)

        assertEquals(listOf(LocationState.PermissionRequired), states)
        assertEquals(0, client.requestCount)
    }

    @Test
    fun permissionGrantedWhileCollectingIsPickedUpOnRefresh() = runTest {
        accessChecker.permissionGranted = false
        val repository = repository()
        collectStates(repository)

        accessChecker.permissionGranted = true
        repository.refresh()
        runCurrent()

        assertEquals(listOf(LocationState.PermissionRequired, LocationState.Locating), states)
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun providerToggledWhileCollectingIsPickedUpOnRefresh() = runTest {
        accessChecker.locationEnabled = false
        val repository = repository()
        collectStates(repository)
        assertEquals(listOf(LocationState.ProviderDisabled), states)
        assertEquals(0, client.requestCount)

        accessChecker.locationEnabled = true
        repository.refresh()
        runCurrent()
        assertEquals(LocationState.Locating, states.last())
        assertEquals(1, client.activeRequests)

        client.send(reading())
        accessChecker.locationEnabled = false
        runCurrent()
        repository.refresh()
        runCurrent()
        assertEquals(listOf(fix(), LocationState.ProviderDisabled), states.takeLast(2))
        assertEquals(0, client.activeRequests)

        accessChecker.locationEnabled = true
        repository.refresh()
        runCurrent()
        assertEquals(LocationState.Locating, states.last())
    }

    @Test
    fun readingsMapPositionAccuracyAndTimestamp() = runTest {
        val repository = repository()
        collectStates(repository)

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
        val repository = repository()
        collectStates(repository)

        client.send(reading(accuracyMeters = null))
        client.send(reading(accuracyMeters = Float.NaN))
        client.send(reading(accuracyMeters = Float.POSITIVE_INFINITY))
        client.send(reading(accuracyMeters = -1f))
        client.send(reading(timestampMillis = 0L))
        client.send(reading(timestampMillis = -10L))
        client.send(reading().copy(latitude = Double.NaN))
        client.send(reading().copy(longitude = 181.0))
        runCurrent()

        assertEquals(listOf(LocationState.Locating), states)

        client.send(reading(accuracyMeters = 0f, timestampMillis = 1L))
        runCurrent()
        assertEquals(fix(accuracyMeters = 0f, timestampMillis = 1L), states.last())
    }

    @Test
    fun mockReadingsAreRejectedWhenPolicyDisallowsThem() = runTest {
        allowMockLocations = false
        val repository = repository()
        collectStates(repository)

        client.send(reading(isMock = true))
        runCurrent()

        assertEquals(listOf(LocationState.Locating), states)

        client.send(reading(accuracyMeters = 5f, isMock = false))
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix(accuracyMeters = 5f)), states)
    }

    @Test
    fun mockReadingsAreAcceptedWhenPolicyAllowsThem() = runTest {
        allowMockLocations = true
        val repository = repository()
        collectStates(repository)

        client.send(reading(accuracyMeters = 6f, isMock = true))
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix(accuracyMeters = 6f)), states)
    }

    @Test
    fun refreshKeepsHealthyActiveStreamWhenAccessIsUnchanged() = runTest {
        val repository = repository()
        collectStates(repository)
        client.send(reading())
        runCurrent()

        repository.refresh()
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix()), states)
        assertEquals(1, client.requestCount)
        assertEquals(1, client.activeRequests)

        client.send(reading(accuracyMeters = 4f))
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix(), fix(accuracyMeters = 4f)), states)
    }

    @Test
    fun upgradingFromApproximateToPreciseRestartsUpdatesAndUpdatesFixFlag() = runTest {
        accessChecker.precisePermissionGranted = false
        val repository = repository()
        assertFalse(repository.hasPrecisePermission())
        collectStates(repository)
        client.send(reading(accuracyMeters = 1_500f))
        runCurrent()

        assertEquals(fix(accuracyMeters = 1_500f, hasPrecisePermission = false), states.last())

        accessChecker.precisePermissionGranted = true
        assertTrue(repository.hasPrecisePermission())
        repository.refresh()
        runCurrent()

        assertEquals(2, client.requestCount)
        assertEquals(1, client.activeRequests)
        assertEquals(fix(accuracyMeters = 1_500f, hasPrecisePermission = false), states.last())

        client.send(reading(accuracyMeters = 5f))
        runCurrent()
        assertEquals(fix(accuracyMeters = 5f, hasPrecisePermission = true), states.last())
    }

    @Test
    fun availabilityLossWhenProviderDisabledUpdatesStatePromptly() = runTest {
        val repository = repository()
        collectStates(repository)
        client.send(reading())
        runCurrent()

        // Temporary signal loss (e.g. underground tunnel) keeps the last fix while location is enabled.
        client.send(LocationClientEvent.AvailabilityChanged(isAvailable = false))
        runCurrent()
        assertEquals(listOf(LocationState.Locating, fix()), states)

        // Disabling location in Quick Settings emits ProviderDisabled without needing refresh().
        accessChecker.locationEnabled = false
        client.send(LocationClientEvent.AvailabilityChanged(isAvailable = false))
        runCurrent()
        assertEquals(listOf(LocationState.Locating, fix(), LocationState.ProviderDisabled), states)

        // Re-enabling location in Quick Settings recovers promptly.
        accessChecker.locationEnabled = true
        client.send(LocationClientEvent.AvailabilityChanged(isAvailable = true))
        runCurrent()
        assertEquals(LocationState.Locating, states.last())
    }

    @Test
    fun startSignalAfterFirstFixKeepsTheFix() = runTest {
        val repository = repository()
        collectStates(repository)

        client.send(reading())
        client.send(LocationClientEvent.Started)
        runCurrent()

        assertEquals(listOf(LocationState.Locating, fix()), states)
    }

    @Test
    fun synchronousClientExceptionMapsToProviderDisabled() = runTest {
        client.failSynchronously = LocationClientException("sync failure")
        val repository = repository()
        collectStates(repository)

        assertEquals(listOf(LocationState.Locating, LocationState.ProviderDisabled), states)
    }

    @Test
    fun permissionRevokedMidStreamWaitsForRefresh() = runTest {
        val repository = repository()
        collectStates(repository)
        client.send(reading())
        client.fail(SecurityException("revoked"))
        runCurrent()
        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS * 2)

        assertEquals(listOf(LocationState.Locating, fix(), LocationState.PermissionRequired), states)
        assertEquals(1, client.requestCount)

        repository.refresh()
        runCurrent()
        client.send(LocationClientEvent.Started)
        runCurrent()

        assertEquals(LocationState.Locating, states.last())
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun failedTimedRetriesStayQuietUntilUpdatesStart() = runTest {
        val repository = repository()
        collectStates(repository)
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

        client.send(LocationClientEvent.Started)
        runCurrent()
        assertEquals(
            listOf(LocationState.Locating, LocationState.ProviderDisabled, LocationState.Locating),
            states,
        )
    }

    @Test
    fun timedRetryReChecksLocationEnabledBeforeCallingClient() = runTest {
        val repository = repository()
        collectStates(repository)
        client.fail(playServicesMissing())
        runCurrent()
        assertEquals(1, client.requestCount)

        accessChecker.locationEnabled = false
        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS)
        runCurrent()
        assertEquals("must not retry while disabled", 1, client.requestCount)
        assertEquals(LocationState.ProviderDisabled, states.last())

        accessChecker.locationEnabled = true
        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS)
        runCurrent()
        assertEquals(2, client.requestCount)
    }

    @Test
    fun permissionLostDuringRetryDoesNotKillSharedStreamAndRecoversOnRefresh() = runTest {
        val repository = repository()
        collectStates(repository)
        client.fail(playServicesMissing())
        runCurrent()
        assertEquals(LocationState.ProviderDisabled, states.last())

        accessChecker.permissionGranted = false
        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS)
        runCurrent()
        assertEquals(LocationState.PermissionRequired, states.last())
        assertEquals(1, client.requestCount)

        accessChecker.permissionGranted = true
        repository.refresh()
        runCurrent()
        assertEquals(LocationState.Locating, states.last())
        assertEquals(2, client.requestCount)
        assertEquals(1, client.activeRequests)

        client.send(reading(accuracyMeters = 5f, timestampMillis = 50_000L))
        runCurrent()
        assertEquals(fix(accuracyMeters = 5f, timestampMillis = 50_000L), states.last())
    }

    @Test
    fun refreshCalledDuringInitialStartupIsNotDropped() = runTest {
        accessChecker.permissionGranted = false
        val repository = repository()
        var triggeredDuringStartup = false
        accessChecker.onPermissionChecked = {
            if (!triggeredDuringStartup) {
                triggeredDuringStartup = true
                accessChecker.permissionGranted = true
                repository.refresh()
            }
        }

        collectStates(repository)

        assertEquals(LocationState.Locating, states.last())
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun refreshRetriesFailedClientImmediately() = runTest {
        val repository = repository()
        collectStates(repository)
        client.fail(playServicesMissing())
        runCurrent()

        repository.refresh()
        runCurrent()

        assertEquals(LocationState.Locating, states.last())

        advanceTimeBy(DefaultLocationRepository.CLIENT_RETRY_DELAY_MILLIS * 2)
        assertEquals(2, client.requestCount)
        assertEquals(1, client.activeRequests)
    }

    @Test
    fun multipleCollectorsShareOneActiveClientRequest() = runTest {
        val repository = repository()
        val firstStates = mutableListOf<LocationState>()
        val secondStates = mutableListOf<LocationState>()

        val firstJob = backgroundScope.launch { repository.observeLocation().collect(firstStates::add) }
        runCurrent()
        client.send(reading(accuracyMeters = 8f, timestampMillis = 1_000L))
        runCurrent()

        val secondJob = backgroundScope.launch { repository.observeLocation().collect(secondStates::add) }
        runCurrent()

        assertEquals(1, client.requestCount)
        assertEquals(1, client.activeRequests)
        assertEquals(listOf(fix(accuracyMeters = 8f, timestampMillis = 1_000L)), secondStates)

        client.send(reading(accuracyMeters = 4f, timestampMillis = 2_000L))
        runCurrent()

        assertEquals(fix(accuracyMeters = 4f, timestampMillis = 2_000L), firstStates.last())
        assertEquals(fix(accuracyMeters = 4f, timestampMillis = 2_000L), secondStates.last())

        firstJob.cancel()
        runCurrent()
        assertEquals(1, client.activeRequests)

        secondJob.cancel()
        runCurrent()
        assertEquals(0, client.activeRequests)
    }

    @Test
    fun cancellingCollectionStopsUpdates() = runTest {
        val repository = repository()
        val collection = collectStates(repository)
        assertEquals(1, client.activeRequests)

        collection.cancel()
        runCurrent()

        assertEquals(0, client.activeRequests)
    }

    private fun TestScope.repository() = DefaultLocationRepository(
        accessChecker = accessChecker,
        client = client,
        mockLocationPolicy = MockLocationPolicy { allowMockLocations },
        sharingScope = backgroundScope,
    )

    private fun TestScope.collectStates(repository: DefaultLocationRepository): Job {
        val job = backgroundScope.launch { repository.observeLocation().collect(states::add) }
        runCurrent()
        return job
    }

    private fun playServicesMissing() = LocationClientException("Play Services missing")

    private fun reading(
        accuracyMeters: Float? = 8f,
        timestampMillis: Long = 1_000L,
        isMock: Boolean = false,
    ) = LocationClientEvent.Reading(
        latitude = 60.17,
        longitude = 24.94,
        accuracyMeters = accuracyMeters,
        timestampMillis = timestampMillis,
        isMock = isMock,
    )

    private fun fix(
        accuracyMeters: Float = 8f,
        timestampMillis: Long = 1_000L,
        hasPrecisePermission: Boolean = true,
    ) = LocationState.Fix(
        position = GeoPoint(60.17, 24.94),
        accuracyMeters = accuracyMeters,
        timestampMillis = timestampMillis,
        hasPrecisePermission = hasPrecisePermission,
    )
}

private class FakeLocationAccessChecker : LocationAccessChecker {
    var permissionGranted = true
    var precisePermissionGranted = true
    var locationEnabled = true
    var onPermissionChecked: (() -> Unit)? = null

    override fun hasPermission(): Boolean {
        val granted = permissionGranted
        onPermissionChecked?.invoke()
        return granted
    }

    override fun hasPrecisePermission() = permissionGranted && precisePermissionGranted

    override fun isLocationEnabled() = locationEnabled
}

private class FakeLocationClient : LocationClient {
    private var updates = Channel<LocationClientEvent>(Channel.UNLIMITED)
    var failSynchronously: Exception? = null
    var requestCount = 0
        private set
    var activeRequests = 0
        private set

    override fun locationUpdates(): Flow<LocationClientEvent> = flow {
        requestCount += 1
        failSynchronously?.let { throw it }
        activeRequests += 1
        updates = Channel(Channel.UNLIMITED)
        emitAll(updates.receiveAsFlow())
    }.onCompletion { if (failSynchronously == null) activeRequests -= 1 }

    fun send(update: LocationClientEvent) {
        updates.trySend(update)
    }

    fun fail(cause: Exception) {
        updates.close(cause)
    }
}
