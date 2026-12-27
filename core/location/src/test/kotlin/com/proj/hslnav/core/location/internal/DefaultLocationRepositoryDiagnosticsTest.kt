package com.proj.hslnav.core.location.internal

import com.proj.hslnav.core.location.LocationDiagnosticEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLocationRepositoryDiagnosticsTest {

    @Test
    fun emitsAcceptedAndRejectedReadingsWithReasons() = runTest {
        val access = object : LocationAccessChecker {
            override fun hasPermission() = true
            override fun hasPrecisePermission() = true
            override fun isLocationEnabled() = true
        }
        val updates = Channel<LocationClientEvent>(Channel.UNLIMITED)
        val client = object : LocationClient {
            override fun locationUpdates(): Flow<LocationClientEvent> = updates.receiveAsFlow()
        }
        val repo = DefaultLocationRepository(
            accessChecker = access,
            client = client,
            mockLocationPolicy = MockLocationPolicy { false },
            sharingScope = backgroundScope,
        )

        val diagnostics = mutableListOf<LocationDiagnosticEvent>()
        backgroundScope.launch {
            repo.observeDiagnostics().collect(diagnostics::add)
        }
        backgroundScope.launch {
            repo.observeLocation().collect {}
        }
        runCurrent()

        updates.trySend(LocationClientEvent.Started)
        updates.trySend(LocationClientEvent.Reading(60.17, 24.94, 12f, 1_000L, isMock = true))
        updates.trySend(LocationClientEvent.Reading(60.17, 24.94, null, 2_000L, isMock = false))
        updates.trySend(LocationClientEvent.Reading(60.17, 24.94, 8f, 3_000L, isMock = false))
        updates.trySend(LocationClientEvent.AvailabilityChanged(isAvailable = false))
        runCurrent()

        val statuses = diagnostics.filterIsInstance<LocationDiagnosticEvent.Status>()
        assertEquals(listOf("updates_started", "availability_changed"), statuses.map { it.kind })

        val readings = diagnostics.filterIsInstance<LocationDiagnosticEvent.Reading>()
        assertEquals(3, readings.size)
        assertFalse(readings[0].accepted)
        assertEquals("mock_disallowed", readings[0].rejectReason)
        assertFalse(readings[1].accepted)
        assertEquals("invalid_accuracy", readings[1].rejectReason)
        assertTrue(readings[2].accepted)
        assertNull(readings[2].rejectReason)
    }
}
