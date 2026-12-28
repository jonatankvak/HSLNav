package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.JourneySource
import com.proj.hslnav.core.testing.fakes.FakeJourneyRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyViewModelTest {

    private val simulatedJourneySource = BundledSimulatedJourneyAssetSource(Dispatchers.Unconfined)
    private val simulatedJourneys = runBlocking { simulatedJourneySource.getSimulatedJourneys() }
    private val metroJourney = simulatedJourneys.first()
    private val metroStopIds = metroJourney.stops.map { it.location.id }
    private val journeyRepository = FakeJourneyRepository()
    private val savedStateHandle = SavedStateHandle(mapOf("simulatedJourneyId" to metroJourney.id))

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun everyCuratedJourneyPlaysInTenToFifteenSeconds() {
        simulatedJourneys.forEach { journey ->
            val seconds = journey.path.lastIndex * PathPointIntervalMillis / 1_000.0
            assertTrue("${journey.title} takes $seconds s", seconds in 10.0..15.0)
        }
    }

    @Test
    fun playback_detectsStopsAsTheRideReachesThem_thenOpensReview() = runTest {
        val viewModel = createViewModel()
        assertEquals(metroStopIds.take(1), viewModel.detectedStopIds())

        playUntilStop(1)
        assertEquals(metroStopIds.take(2), viewModel.detectedStopIds())
        assertFalse(viewModel.uiState.value.isFinished)

        advanceTimeBy(12_000)
        assertEquals(metroStopIds, viewModel.detectedStopIds())
        assertTrue(viewModel.uiState.value.isFinished)
        assertTrue(journeyRepository.savedJourneys.isEmpty())
    }

    @Test
    fun finishNow_keepsOnlyWhatWasRecordedSoFar() = runTest {
        val viewModel = createViewModel()
        playUntilStop(1)
        viewModel.onFinishNow()
        advanceTimeBy(12_000)

        assertTrue(viewModel.uiState.value.isFinished)
        assertEquals(metroStopIds.take(2), viewModel.detectedStopIds())

        viewModel.onAccept()
        runCurrent()
        val saved = journeyRepository.savedJourneys.single()
        assertEquals(metroJourney.path.take(metroJourney.stops[1].pathIndex + 1), saved.path.map { it.position })
        assertEquals(saved.path.last().recordedAtEpochMillis, saved.finishedAtEpochMillis)
    }

    @Test
    fun accept_savesOnlyKeptStopsWithTheirStations() = runTest {
        val viewModel = createViewModel()
        advanceTimeBy(12_000)
        viewModel.onStopKeptChange(metroStopIds[0], isKept = false)
        viewModel.onStopKeptChange(metroStopIds[2], isKept = false)
        viewModel.onStopKeptChange(metroStopIds[2], isKept = true)
        viewModel.onAccept()
        runCurrent()

        val saved = journeyRepository.savedJourneys.single()
        assertEquals(metroStopIds.drop(1), saved.visitedStops.map { it.stopId })
        assertEquals("HSL:1000103", saved.visitedStops.first().transitLocationId)
        assertEquals(JourneySource.SIMULATED, saved.source)
        assertEquals(saved.id, viewModel.uiState.value.acceptedJourneyId)
    }

    @Test
    fun accept_isIgnoredWhenNoStopIsKept() = runTest {
        val viewModel = createViewModel()
        viewModel.onFinishNow()
        viewModel.onStopKeptChange(metroStopIds.first(), isKept = false)
        viewModel.onAccept()
        runCurrent()

        assertTrue(journeyRepository.savedJourneys.isEmpty())
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun accept_savesOnceOnRepeatedTaps() = runTest {
        val viewModel = createViewModel()
        advanceTimeBy(12_000)
        viewModel.onAccept()
        viewModel.onAccept()
        runCurrent()
        viewModel.onAccept()
        runCurrent()

        assertEquals(1, journeyRepository.savedJourneys.size)
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun accept_canBeRetriedAfterAFailedSave() = runTest {
        journeyRepository.saveFailure = IOException("disk full")
        val viewModel = createViewModel()
        advanceTimeBy(12_000)
        viewModel.onAccept()
        runCurrent()
        assertTrue(viewModel.uiState.value.saveFailed)
        assertNull(viewModel.uiState.value.acceptedJourneyId)

        journeyRepository.saveFailure = null
        viewModel.onAccept()
        runCurrent()
        assertFalse(viewModel.uiState.value.saveFailed)
        assertEquals(1, journeyRepository.savedJourneys.size)
    }

    @Test
    fun processDeathDuringPlayback_continuesFromTheSavedPoint() = runTest {
        createViewModel()
        playUntilStop(2)
        val restored = createViewModel(savedStateHandle.restoredAfterProcessDeath())

        assertEquals(metroStopIds.take(3), restored.detectedStopIds())
        assertFalse(restored.uiState.value.isFinished)
        advanceTimeBy(12_000)
        assertEquals(metroStopIds, restored.detectedStopIds())
        assertTrue(restored.uiState.value.isFinished)
    }

    @Test
    fun processDeathDuringReview_keepsDeselectedStops() = runTest {
        val viewModel = createViewModel()
        playUntilStop(2)
        viewModel.onFinishNow()
        viewModel.onStopKeptChange(metroStopIds[1], isKept = false)
        val restored = createViewModel(savedStateHandle.restoredAfterProcessDeath())
        advanceTimeBy(12_000)

        assertTrue(restored.uiState.value.isFinished)
        assertEquals(setOf(metroStopIds[1]), restored.uiState.value.deselectedStopIds)
        assertEquals(metroStopIds.take(3), restored.detectedStopIds())
    }

    @Test
    fun processDeathAfterSaving_opensTheRevealWithoutSavingAgain() = runTest {
        val viewModel = createViewModel()
        advanceTimeBy(12_000)
        viewModel.onAccept()
        runCurrent()
        val restored = createViewModel(savedStateHandle.restoredAfterProcessDeath())
        restored.onAccept()
        runCurrent()

        assertNotNull(restored.uiState.value.acceptedJourneyId)
        assertEquals(viewModel.uiState.value.acceptedJourneyId, restored.uiState.value.acceptedJourneyId)
        assertEquals(1, journeyRepository.savedJourneys.size)
    }

    @Test
    fun acceptBeforeTheSavedJourneyIsFound_opensTheRevealWithoutAnError() = runTest {
        val viewModel = createViewModel()
        advanceTimeBy(12_000)
        viewModel.onAccept()
        runCurrent()

        // Not run yet, so the lookup at startup has not found the saved journey.
        val restored = JourneyViewModel(
            savedStateHandle = savedStateHandle.restoredAfterProcessDeath(),
            simulatedJourneyId = metroJourney.id,
            simulatedJourneySource = simulatedJourneySource,
            journeyRepository = journeyRepository,
        )
        restored.onAccept()
        runCurrent()

        assertFalse(restored.uiState.value.saveFailed)
        assertNotNull(restored.uiState.value.acceptedJourneyId)
        assertEquals(1, journeyRepository.savedJourneys.size)
    }

    @Test
    fun whileTheJourneyLoads_tapsAreIgnoredAndPlaybackStillStarts() = runTest {
        // Not run yet, so the bundled journey has not been read.
        val viewModel = JourneyViewModel(
            savedStateHandle = savedStateHandle,
            simulatedJourneyId = metroJourney.id,
            simulatedJourneySource = simulatedJourneySource,
            journeyRepository = journeyRepository,
        )
        assertTrue(viewModel.uiState.value.isLoading)
        viewModel.onFinishNow()
        viewModel.onAccept()

        runCurrent()
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isFinished)
        playUntilStop(1)
        assertEquals(metroStopIds.take(2), viewModel.detectedStopIds())
    }

    @Test
    fun missingSimulatedJourneyId_setsUnavailableStateWithoutCrashing() = runTest {
        val viewModel = createViewModel(
            handle = SavedStateHandle(),
            simulatedJourneyId = "unknown-route",
        )

        assertTrue(viewModel.uiState.value.isJourneyUnavailable)
        viewModel.onFinishNow()
        viewModel.onAccept()
        runCurrent()
        assertTrue(journeyRepository.savedJourneys.isEmpty())
    }

    private fun TestScope.createViewModel(
        handle: SavedStateHandle = savedStateHandle,
        simulatedJourneyId: String? = metroJourney.id,
    ): JourneyViewModel {
        val viewModel = JourneyViewModel(
            savedStateHandle = handle,
            simulatedJourneyId = simulatedJourneyId,
            simulatedJourneySource = simulatedJourneySource,
            journeyRepository = journeyRepository,
        )
        runCurrent()
        return viewModel
    }

    private fun TestScope.playUntilStop(index: Int) {
        advanceTimeBy(metroJourney.stops[index].pathIndex * PathPointIntervalMillis)
        runCurrent()
    }

    private fun JourneyViewModel.detectedStopIds() = uiState.value.detectedStops.map { it.location.id }

    private fun SavedStateHandle.restoredAfterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any>(it) })
}
