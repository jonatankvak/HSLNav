package com.proj.hslnav.core.location.internal

import android.location.Location
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationResult
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FusedLocationClientTest {
    private val fused = RecordingFusedProvider()

    @Test
    fun unavailablePlayServicesFailsWithoutRequestingUpdates() {
        val client = FusedLocationClient(fused.client) { ConnectionResult.SERVICE_MISSING }

        assertTrue(client.failure() is LocationClientException)
        assertNull(fused.requestedCallback)
    }

    @Test
    fun acceptedRequestSignalsStartedThenDeliversReadingsAndIsRemoved() {
        fused.registration.setResult(null)
        fused.onRequest = { callback ->
            callback.onLocationResult(
                LocationResult.create(listOf(location(accuracyMeters = 7.5f), location(accuracyMeters = null))),
            )
        }

        val updates = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { availableClient().locationUpdates().take(3).toList() }
        }

        assertEquals(
            setOf(LocationClientEvent.Started, reading(accuracyMeters = 7.5f), reading(accuracyMeters = null)),
            updates.toSet(),
        )
        assertSame(fused.requestedCallback, fused.removedCallback)
    }

    @Test
    fun revokedPermissionReportedByTheTaskStaysASecurityException() {
        fused.registration.setException(SecurityException("revoked"))

        assertTrue(availableClient().failure() is SecurityException)
        assertSame(fused.requestedCallback, fused.removedCallback)
    }

    @Test
    fun revokedPermissionThrownByTheRequestStaysASecurityException() {
        fused.onRequest = { throw SecurityException("revoked") }

        assertTrue(availableClient().failure() is SecurityException)
    }

    @Test
    fun otherTaskFailuresBecomeClientExceptions() {
        fused.registration.setException(IllegalStateException("not connected"))

        assertTrue(availableClient().failure() is LocationClientException)
        assertSame(fused.requestedCallback, fused.removedCallback)
    }

    @Test
    fun otherSynchronousRequestFailuresBecomeClientExceptions() {
        fused.onRequest = { throw IllegalStateException("binder failed") }

        assertTrue(availableClient().failure() is LocationClientException)
    }

    @Test
    fun batchedLocationResultsAreAllDeliveredUpToBufferCapacity() {
        fused.registration.setResult(null)
        val batch = (1..10).map { index ->
            location(accuracyMeters = 5f, timestampMillis = index * 1_000L)
        }
        fused.onRequest = { callback ->
            callback.onLocationResult(LocationResult.create(batch))
        }

        val updates = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { availableClient().locationUpdates().take(11).toList() }
        }
        val readings = updates.filterIsInstance<LocationClientEvent.Reading>()

        assertEquals(10, readings.size)
        assertEquals((1..10).map { it * 1_000L }, readings.map { it.timestampMillis })
    }

    @Test
    fun mockLocationSetsIsMockFlagOnReading() {
        fused.registration.setResult(null)
        val mockLocation = location(accuracyMeters = 5f).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                isMock = true
            } else {
                @Suppress("DEPRECATION")
                val setMock = Location::class.java.getMethod("setIsFromMockProvider", Boolean::class.javaPrimitiveType)
                setMock.invoke(this, true)
            }
        }
        fused.onRequest = { callback ->
            callback.onLocationResult(LocationResult.create(listOf(mockLocation)))
        }

        val updates = runBlocking {
            withTimeout(TIMEOUT_MILLIS) { availableClient().locationUpdates().take(2).toList() }
        }

        assertTrue(reading(accuracyMeters = 5f, isMock = true) in updates)
    }

    private fun availableClient() = FusedLocationClient(fused.client) { ConnectionResult.SUCCESS }

    private fun FusedLocationClient.failure(): Throwable? = runCatching {
        runBlocking { withTimeout(TIMEOUT_MILLIS) { locationUpdates().first() } }
    }.exceptionOrNull()

    private fun location(accuracyMeters: Float?, timestampMillis: Long = 1_000L) = Location("test").apply {
        latitude = 60.17
        longitude = 24.94
        time = timestampMillis
        accuracyMeters?.let { accuracy = it }
    }

    private fun reading(accuracyMeters: Float?, isMock: Boolean = false) = LocationClientEvent.Reading(
        latitude = 60.17,
        longitude = 24.94,
        accuracyMeters = accuracyMeters,
        timestampMillis = 1_000L,
        isMock = isMock,
    )

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}

/** Records the update request and its removal; every other Play Services call fails the test. */
private class RecordingFusedProvider {
    val registration = TaskCompletionSource<Void>()
    var onRequest: (LocationCallback) -> Unit = {}
    var requestedCallback: LocationCallback? = null
        private set
    var removedCallback: LocationCallback? = null
        private set

    val client = Proxy.newProxyInstance(
        FusedLocationProviderClient::class.java.classLoader,
        arrayOf(FusedLocationProviderClient::class.java),
    ) { _, method, arguments ->
        val callback = arguments.firstNotNullOf { it as? LocationCallback }
        when (method.name) {
            "requestLocationUpdates" -> request(callback)
            "removeLocationUpdates" -> remove(callback)
            else -> error("Unexpected call to ${method.name}")
        }
    } as FusedLocationProviderClient

    private fun request(callback: LocationCallback): Task<Void> {
        requestedCallback = callback
        onRequest(callback)
        return registration.task
    }

    private fun remove(callback: LocationCallback): Task<Void> {
        removedCallback = callback
        return Tasks.forResult(null)
    }
}
