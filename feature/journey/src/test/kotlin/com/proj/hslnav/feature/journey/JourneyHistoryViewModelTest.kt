package com.proj.hslnav.feature.journey

import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JourneyHistoryViewModelTest {

    private val journey = sampleSimulatedMetroJourney()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun followsAcceptedJourneysAndReset() = runTest {
        val repository = FakeProgressionRepository()
        val viewModel = JourneyHistoryViewModel(repository, dispatcher)
        assertEquals(emptyList<JourneyHistoryEntry>(), viewModel.awaitEntries { it.isEmpty() })

        repository.setJourneys(listOf(journey))
        assertEquals(listOf(journey), viewModel.awaitEntries { it.isNotEmpty() }.map { it.journey })

        repository.setJourneys(emptyList())
        assertEquals(emptyList<JourneyHistoryEntry>(), viewModel.awaitEntries { it.isEmpty() })
    }

    @Test
    fun showsAnErrorWhenNothingCouldBeLoaded() = runTest {
        val viewModel = createViewModel(flow { error("database unavailable") })

        assertEquals(
            JourneyHistoryUiState.Error,
            viewModel.uiState.first { it != JourneyHistoryUiState.Loading },
        )
    }

    @Test
    fun failureAfterLoading_keepsTheLastHistory() = runTest {
        val entries = listOf(JourneyHistoryEntry(journey, xpEarned = 10))
        val failure = CompletableDeferred<Nothing>()
        val viewModel = createViewModel(
            flow {
                emit(entries)
                failure.await()
            },
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(JourneyHistoryUiState.Content(entries), viewModel.uiState.value)

        failure.completeExceptionally(IllegalStateException("database unavailable"))
        assertEquals(JourneyHistoryUiState.Content(entries), viewModel.uiState.value)
    }

    @Test
    fun returningToTheTab_showsTheLastHistoryWhileLoadingAgain() = runTest {
        val entries = listOf(JourneyHistoryEntry(journey, xpEarned = 10))
        var subscriptions = 0
        val viewModel = createViewModel(
            flow {
                if (subscriptions++ == 0) emit(entries)
                awaitCancellation()
            },
        )
        viewModel.awaitEntries { it.isNotEmpty() }

        assertEquals(JourneyHistoryUiState.Content(entries), viewModel.uiState.first())
    }

    private suspend fun JourneyHistoryViewModel.awaitEntries(
        predicate: (List<JourneyHistoryEntry>) -> Boolean,
    ): List<JourneyHistoryEntry> {
        val state = uiState.first { it is JourneyHistoryUiState.Content && predicate(it.entries) }
        return (state as JourneyHistoryUiState.Content).entries
    }

    private fun createViewModel(history: Flow<List<JourneyHistoryEntry>>) = JourneyHistoryViewModel(
        object : ProgressionRepository by FakeProgressionRepository() {
            override fun observeJourneyHistory() = history
        },
        dispatcher,
    )
}
