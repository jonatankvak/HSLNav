package com.helstop.feature.journey

import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.testing.fakes.FakeProgressionRepository
import com.helstop.core.testing.fixtures.sampleMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private val journey = sampleMetroJourney()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun followsAcceptedJourneysAndReset() = runTest {
        val repository = FakeProgressionRepository()
        val viewModel = JourneyHistoryViewModel(repository, dispatcher)
        assertEquals(emptyList<JourneyHistoryItem>(), viewModel.awaitJourneys { it.isEmpty() })

        repository.setJourneys(listOf(journey))
        assertEquals(listOf(journey.id), viewModel.awaitJourneys { it.isNotEmpty() }.map { it.id })

        repository.setJourneys(emptyList())
        assertEquals(emptyList<JourneyHistoryItem>(), viewModel.awaitJourneys { it.isEmpty() })
    }

    @Test
    fun failedLoad_showsAnErrorUntilRetryLoadsTheHistory() = runTest {
        val entries = FakeProgressionRepository(initialJourneys = listOf(journey)).observeJourneyHistory().first()
        var attempts = 0
        val viewModel = createViewModel(
            flow {
                if (attempts++ == 0) error("database unavailable")
                emit(entries)
            },
        )
        backgroundScope.launch(dispatcher) { viewModel.uiState.collect {} }
        assertEquals(JourneyHistoryUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()
        assertEquals(
            JourneyHistoryUiState.Content(entries.map { it.toHistoryItem() }),
            viewModel.uiState.value,
        )
    }

    private suspend fun JourneyHistoryViewModel.awaitJourneys(
        predicate: (List<JourneyHistoryItem>) -> Boolean,
    ): List<JourneyHistoryItem> {
        val state = uiState.first { it is JourneyHistoryUiState.Content && predicate(it.journeys) }
        return (state as JourneyHistoryUiState.Content).journeys
    }

    private fun createViewModel(history: Flow<List<JourneyHistoryEntry>>) = JourneyHistoryViewModel(
        object : ProgressionRepository by FakeProgressionRepository() {
            override fun observeJourneyHistory() = history
        },
        dispatcher,
    )
}
