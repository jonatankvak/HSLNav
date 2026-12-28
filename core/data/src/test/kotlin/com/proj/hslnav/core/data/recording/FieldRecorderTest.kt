package com.proj.hslnav.core.data.recording

import com.proj.hslnav.core.data.rides.RideMatcher
import com.proj.hslnav.core.data.rides.TestVehicle
import com.proj.hslnav.core.data.rides.passenger
import com.proj.hslnav.core.data.rides.stopsEvery
import com.proj.hslnav.core.data.rides.toMillis
import com.proj.hslnav.core.location.LocationDiagnosticEvent
import com.proj.hslnav.core.model.RideStatus
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FieldRecorderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writesValidJsonlOneFilePerSessionAndMarksProblems() = runTest {
        val dir = tempFolder.newFolder("recordings")
        var now = 1_700_000_000_000L
        var enabledPref = true
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024, clockMillis = { now }),
            readEnabledPreference = { enabledPref },
            writeEnabledPreference = { enabledPref = it },
            clockMillis = { now },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

        recorder.record(
            FieldRecordingEvent.AppStart(
                ts = now,
                sessionId = "s1",
                versionName = "0.0.1",
                versionCode = 7,
                isDebug = false,
                sdkInt = 35,
                device = "Pixel 9",
                lastExitReason = "USER_REQUESTED",
            ),
            flushImmediately = true,
        )
        now += 2_000L
        assertTrue(recorder.markProblem(screen = "explore", note = "missed stop"))
        recorder.flushPendingForTest()

        val files = dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty()
        assertEquals(1, files.size)
        val lines = files.single().readLines()
        assertEquals(2, lines.size)
        val events = lines.map { FieldRecordingJson.decodeFromString<FieldRecordingEvent>(it) }
        assertTrue(events[0] is FieldRecordingEvent.AppStart)
        val mark = events[1] as FieldRecordingEvent.ProblemMark
        assertEquals("explore", mark.screen)
        assertEquals("missed stop", mark.note)
    }

    @Test
    fun writesNothingWhileRecordingIsOff() = runTest {
        val dir = tempFolder.newFolder("recordings-off")
        var enabledPref = false
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024),
            readEnabledPreference = { enabledPref },
            writeEnabledPreference = { enabledPref = it },
            clockMillis = { 1_000L },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

        recorder.record(FieldRecordingEvent.Lifecycle(ts = 1_000L, state = "foreground"), flushImmediately = true)
        assertFalse(recorder.markProblem())
        recorder.recordCrashSynchronously("main", "RuntimeException", "boom", listOf("at Foo.bar"))
        recorder.flushPendingForTest()

        assertEquals(0, dir.listFiles().orEmpty().size)

        // Turning off mid-session stops writing immediately.
        recorder.setEnabled(true)
        recorder.record(FieldRecordingEvent.Lifecycle(ts = 2_000L, state = "foreground"), flushImmediately = true)
        recorder.flushPendingForTest()
        val file = dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().single()
        val sizeBeforeOff = file.length()
        assertTrue(sizeBeforeOff > 0L)

        recorder.setEnabled(false)
        recorder.record(FieldRecordingEvent.Lifecycle(ts = 3_000L, state = "background"), flushImmediately = true)
        recorder.flushPendingForTest()
        assertEquals(sizeBeforeOff, file.length())
    }

    @Test
    fun eventsWaitUntilTheSettingIsKnown() = runTest {
        listOf(true, false).forEach { savedSetting ->
            val dir = tempFolder.newFolder("recordings-early-$savedSetting")
            val setting = CompletableDeferred<Boolean>()
            val recorder = recorder(dir, read = setting::await)

            recorder.record(FieldRecordingEvent.Lifecycle(ts = 1_000L, state = "foreground"))
            assertFalse(recorder.status.value.isRecording)
            assertEquals(emptyList<FieldRecordingEvent>(), dir.recordedEvents())

            setting.complete(savedSetting)
            recorder.flushPendingForTest()
            assertEquals(savedSetting, recorder.status.value.isRecording)
            assertEquals(if (savedSetting) 1 else 0, dir.recordedEvents().size)
        }
    }

    @Test
    fun crashBeforeTheSettingIsKnownKeepsTheEventsBeforeIt() = runTest {
        listOf(true, false).forEach { savedSetting ->
            val dir = tempFolder.newFolder("recordings-early-crash-$savedSetting")
            // The writer never gets to run, as in a crash right after the app starts.
            val recorder = recorder(dir, read = { savedSetting }, StandardTestDispatcher(testScheduler))

            recorder.record(FieldRecordingEvent.Lifecycle(ts = 1_000L, state = "foreground"))
            recorder.recordCrashSynchronously("main", "RuntimeException", "boom", listOf("at Foo.bar"))

            val types = dir.recordedEvents().map { it::class }
            val expected = listOf(FieldRecordingEvent.Lifecycle::class, FieldRecordingEvent.Crash::class)
            assertEquals(if (savedSetting) expected else emptyList<Any>(), types)
        }
    }

    @Test
    fun aChoiceMadeBeforeTheSettingIsKnownWins() = runTest {
        val dir = tempFolder.newFolder("recordings-early-off")
        val setting = CompletableDeferred<Boolean>()
        var saved: Boolean? = null
        val recorder = recorder(dir, read = setting::await, write = { saved = it })

        recorder.setEnabled(false)
        setting.complete(true)
        recorder.flushPendingForTest()

        assertFalse(recorder.status.value.isEnabled)
        assertEquals(false, saved)
        assertEquals(0, dir.listFiles().orEmpty().size)
    }

    @Test
    fun recordingGoesOnWhenTheSettingCannotBeSaved() = runTest {
        val dir = tempFolder.newFolder("recordings-setting-fails")
        val recorder = recorder(dir, read = { false }, write = { throw IOException("disk full") })

        recorder.setEnabled(true)
        recorder.record(FieldRecordingEvent.Lifecycle(ts = 1_000L, state = "foreground"))
        recorder.flushPendingForTest()

        assertEquals(1, dir.recordedEvents().size)
    }

    private fun TestScope.recorder(
        dir: File,
        read: suspend () -> Boolean,
        writerDispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler),
        write: suspend (Boolean) -> Unit = {},
    ) = DefaultFieldRecorder(
        storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024),
        readEnabledPreference = read,
        writeEnabledPreference = write,
        clockMillis = { 1_000L },
        writerDispatcher = writerDispatcher,
        scope = backgroundScope,
    )

    private fun File.recordedEvents(): List<FieldRecordingEvent> = listFiles().orEmpty()
        .flatMap(File::readLines)
        .map { FieldRecordingJson.decodeFromString<FieldRecordingEvent>(it) }

    @Test
    fun storageLimitDeletesOldestFinishedRecordingFirstAndNeverDeletesActiveFile() = runTest {
        val dir = tempFolder.newFolder("recordings-cap")
        val oldest = File(dir, "hslnav-20260101-000001-aaaaaaaa.jsonl").apply {
            writeText("x".repeat(700) + "\n")
            setLastModified(1_000L)
        }
        val newer = File(dir, "hslnav-20260101-000002-bbbbbbbb.jsonl").apply {
            writeText("y".repeat(700) + "\n")
            setLastModified(2_000L)
        }
        val storage = FieldRecordingStorage(dir, maxTotalBytes = 1_100L, clockMillis = { 3_000L })
        val active = storage.openNewFile()
        assertFalse("Oldest finished file should be evicted first", oldest.exists())
        assertTrue("Newer finished file fits under limit", newer.exists())
        assertTrue("Active file exists", active.exists())

        // Growing the active file evicts the remaining finished file, never the active file itself.
        storage.appendLine("z".repeat(500), flushNow = true)
        assertFalse("Newer finished file should now be evicted", newer.exists())
        assertTrue("Active file must never be deleted", active.exists())

        // Exceeding the cap with only the active file remaining stops recording with a clear error.
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 50L, clockMillis = { 4_000L }),
            readEnabledPreference = { true },
            writeEnabledPreference = {},
            clockMillis = { 4_000L },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )
        recorder.record(
            FieldRecordingEvent.Lifecycle(ts = 4_000L, state = "a".repeat(200)),
            flushImmediately = true,
        )
        recorder.flushPendingForTest()
        assertFalse(recorder.status.value.isRecording)
        assertNotNull(recorder.status.value.stoppedReason)
    }

    @Test
    fun crashWriteLeavesReadableJsonlLineAndRedactsApiKeys() = runTest {
        val dir = tempFolder.newFolder("recordings-crash")
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024),
            readEnabledPreference = { true },
            writeEnabledPreference = {},
            clockMillis = { 5_000L },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )
        recorder.flushPendingForTest()

        recorder.recordCrashSynchronously(
            threadName = "main",
            exceptionClass = "java.lang.IllegalStateException",
            message = "Failed digitransit-subscription-key=super-secret-123",
            stackTrace = listOf("com.proj.hslnav.MainActivity.onCreate(MainActivity.kt:42)"),
        )

        val file = dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().single()
        val decoded = file.readLines().map { FieldRecordingJson.decodeFromString<FieldRecordingEvent>(it) }
        val crash = decoded.filterIsInstance<FieldRecordingEvent.Crash>().single()
        assertFalse(crash.message.orEmpty().contains("super-secret-123"))
        assertTrue(crash.message.orEmpty().contains("[REDACTED]"))
    }

    @Test
    fun recordedTripReplaysThroughRideMatcherToExactVerifiedRide() = runTest {
        val dir = tempFolder.newFolder("recordings-replay")
        val tram = TestVehicle(stopsEvery(spacing = 400, count = 8), route = "4")
        val passenger = tram.passenger(boarding = 0, exit = 4)
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024),
            readEnabledPreference = { true },
            writeEnabledPreference = {},
            clockMillis = { 0.toMillis() },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

        val firstSighting = tram.sightings(0..0).single()
        val trip = requireNotNull(firstSighting.trip)
        recorder.record(
            FieldRecordingEvent.TripLookup(
                ts = 0.toMillis(),
                routeId = firstSighting.routeId,
                dir = firstSighting.directionId,
                startTime = "36000",
                serviceDate = trip.serviceDate.toString(),
                outcome = "found",
                tripId = trip.id,
                stops = trip.toRecordedStops(),
            ),
            flushImmediately = true,
        )

        val endSecond = tram.arrivesAt(4) + 120
        for (sec in 0..endSecond) {
            if (sec % 5 == 0) {
                val geo = passenger(sec).toGeoPoint()
                recorder.record(
                    FieldRecordingEvent.LocationRaw(
                        ts = sec.toMillis(),
                        lat = geo.latitude,
                        lon = geo.longitude,
                        accuracyM = 10f,
                        fixAtMs = sec.toMillis(),
                        isMock = false,
                        precise = true,
                        accepted = true,
                    ),
                )
            }
            tram.sightings(sec..sec).forEach { v ->
                recorder.record(
                    FieldRecordingEvent.VehiclePosition(
                        ts = sec.toMillis(),
                        op = v.id.operatorId,
                        veh = v.id.vehicleNumber,
                        mode = v.mode.name,
                        routeId = v.routeId,
                        routeName = v.routeName,
                        dir = v.directionId,
                        lat = v.position.latitude,
                        lon = v.position.longitude,
                        src = v.positionSource.name,
                        posAtMs = v.positionAtEpochMillis,
                        curStopId = v.currentStopId,
                        nextStopId = v.nextStopId,
                        serviceDate = trip.serviceDate.toString(),
                        startTime = "36000",
                    ),
                )
            }
        }
        recorder.flushPendingForTest()

        val file = dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().single()
        val rideLog = file.useLines { lines -> FieldRecordingReplay.parseRideLog(lines) }
        val matches = RideMatcher(acceptsFakeLocations = false).match(rideLog)

        assertEquals(1, matches.rides.size)
        val matched = matches.rides.single()
        assertEquals(RideStatus.VERIFIED, matched.status)
        assertEquals("4", matched.options.single().vehicle?.routeName)
        assertEquals(
            listOf("S0", "S1", "S2", "S3", "S4"),
            matched.options.single().stops.map { it.stop.location.id },
        )
    }

    @Test
    fun nonFiniteRejectedGpsReadingIsEncodedSafelyWithoutCrashingWriter() = runTest {
        val dir = tempFolder.newFolder("recordings-nan")
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 10 * 1024 * 1024),
            readEnabledPreference = { true },
            writeEnabledPreference = {},
            clockMillis = { 1_000L },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

        val badReading = LocationDiagnosticEvent.Reading(
            recordedAtEpochMillis = 1_000L,
            latitude = Double.NaN,
            longitude = Double.POSITIVE_INFINITY,
            accuracyMeters = Float.NaN,
            fixTimestampMillis = 1_000L,
            isMock = false,
            hasPrecisePermission = true,
            accepted = false,
            rejectReason = "invalid_accuracy",
        ).toRecordingEvent()
        recorder.record(badReading, flushImmediately = true)
        recorder.record(FieldRecordingEvent.Lifecycle(ts = 2_000L, state = "foreground"), flushImmediately = true)
        recorder.flushPendingForTest()

        val file = dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().single()
        val decoded = file.readLines().map {
            FieldRecordingJson.decodeFromString(FieldRecordingEvent.serializer(), it)
        }
        assertEquals(2, decoded.size)
        val raw = decoded[0] as FieldRecordingEvent.LocationRaw
        assertEquals(null, raw.lat)
        assertEquals(null, raw.lon)
        assertEquals(null, raw.accuracyM)
        assertEquals("invalid_accuracy", raw.rejectReason)
    }

    @Test
    fun deleteAllRecordingsClearsFilesWhileEnabledAndDisabledAndRecoversFromError() = runTest {
        val dir = tempFolder.newFolder("recordings-delete")
        File(dir, "hslnav-20260101-000001-old00001.jsonl")
            .writeText("{\"type\":\"lifecycle\",\"ts\":1,\"state\":\"fg\"}\n")
        val recorder = DefaultFieldRecorder(
            storage = FieldRecordingStorage(dir, maxTotalBytes = 50L),
            readEnabledPreference = { true },
            writeEnabledPreference = {},
            clockMillis = { 2_000L },
            writerDispatcher = UnconfinedTestDispatcher(testScheduler),
            scope = backgroundScope,
        )
        recorder.record(FieldRecordingEvent.Lifecycle(ts = 2_000L, state = "x".repeat(200)), flushImmediately = true)
        recorder.flushPendingForTest()
        assertNotNull(recorder.status.value.stoppedReason)

        assertTrue(recorder.deleteAllRecordings().isSuccess)
        assertEquals(null, recorder.status.value.stoppedReason)
        assertTrue(recorder.status.value.isRecording)
        assertEquals(1, recorder.status.value.fileCount)

        recorder.setEnabled(false)
        assertTrue(recorder.deleteAllRecordings().isSuccess)
        assertEquals(0, recorder.status.value.fileCount)
        assertEquals(0, dir.listFiles { f -> f.name.endsWith(".jsonl") }.orEmpty().size)
    }

    @Test
    fun replayCollapsesOfflinePeriodTransitionsAndSlicesByJourneyId() {
        val lines = listOf(
            FieldRecordingEvent.OngoingEvent(ts = 1_000L, journeyId = "j1", action = "start", phase = "TRACKING"),
            FieldRecordingEvent.LocationRaw(
                ts = 2_000L,
                lat = 60.17,
                lon = 24.94,
                accuracyM = 8f,
                fixAtMs = 2_000L,
                isMock = false,
                precise = true,
                accepted = true,
            ),
            FieldRecordingEvent.VehiclePosition(
                ts = 2_100L,
                op = 40,
                veh = 1,
                mode = "TRAM",
                routeId = "HSL:4",
                routeName = "4",
                dir = 0,
                lat = 60.17,
                lon = 24.94,
                src = "GPS",
                posAtMs = 2_100L,
            ),
            FieldRecordingEvent.OfflinePeriod(
                ts = 2_500L,
                journeyId = "j1",
                isOffline = true,
                startedAtMs = 2_500L,
                endedAtMs = null,
                periodCount = 1,
            ),
            FieldRecordingEvent.OfflinePeriod(
                ts = 4_000L,
                journeyId = "j1",
                isOffline = false,
                startedAtMs = 2_500L,
                endedAtMs = 4_000L,
                periodCount = 1,
            ),
            FieldRecordingEvent.OngoingEvent(ts = 5_000L, journeyId = "j1", action = "finish", phase = "VERIFYING"),
            FieldRecordingEvent.OngoingEvent(ts = 9_000L, journeyId = "j2", action = "start", phase = "TRACKING"),
            FieldRecordingEvent.LocationRaw(
                ts = 10_000L,
                lat = 60.18,
                lon = 24.95,
                accuracyM = 8f,
                fixAtMs = 10_000L,
                isMock = false,
                precise = true,
                accepted = true,
            ),
        ).map { FieldRecordingJson.encodeToString(FieldRecordingEvent.serializer(), it) }

        val j1Log = FieldRecordingReplay.parseRideLog(lines.asSequence(), journeyId = "j1")
        assertEquals(1, j1Log.fixes.size)
        assertEquals(2_000L, j1Log.fixes.single().atEpochMillis)
        assertEquals(1, j1Log.offlinePeriods.size)
        assertEquals(2_500L, j1Log.offlinePeriods.single().startedAtEpochMillis)
        assertEquals(4_000L, j1Log.offlinePeriods.single().endedAtEpochMillis)
        assertFalse(j1Log.isOfflineNow)

        val unknownLog = FieldRecordingReplay.parseRideLog(lines.asSequence(), journeyId = "does-not-exist")
        assertTrue(unknownLog.fixes.isEmpty())
        assertTrue(unknownLog.vehicleSightings.isEmpty())
        assertTrue(unknownLog.offlinePeriods.isEmpty())
        assertEquals(0L, unknownLog.nowEpochMillis)
    }

    @Test
    fun sanitizeDiagnosticDetailRedactsJsonQuotedKeysAndBearerTokens() {
        val raw = """{"digitransit-subscription-key": "top-secret-999"} header=Bearer abc.def.ghi"""
        val sanitized = sanitizeDiagnosticDetail(raw).orEmpty()
        assertFalse(sanitized.contains("top-secret-999"))
        assertFalse(sanitized.contains("abc.def.ghi"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }
}
