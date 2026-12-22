package com.proj.hslnav.feature.journey

import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.testing.fakes.FakeProgressionRepository
import com.proj.hslnav.core.testing.fixtures.sampleSimulatedMetroJourney
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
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

    private lateinit var viewModel: JourneyHistoryViewModel

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        // Loading runs on a background thread and must be done before the main dispatcher is reset.
        runBlocking { viewModel.viewModelScope.coroutineContext.job.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    @Test
    fun followsAcceptedJourneysAndReset() = runTest {
        val repository = FakeProgressionRepository()
        viewModel = JourneyHistoryViewModel(repository)
        assertEquals(emptyList<JourneyHistoryEntry>(), viewModel.awaitEntries { it.isEmpty() })

        repository.setJourneys(listOf(journey))
        assertEquals(listOf(journey), viewModel.awaitEntries { it.isNotEmpty() }.map { it.journey })

        repository.setJourneys(emptyList())
        assertEquals(emptyList<JourneyHistoryEntry>(), viewModel.awaitEntries { it.isEmpty() })
    }

    @Test
    fun showsAnErrorWhenNothingCouldBeLoaded() = runTest {
        viewModel = JourneyHistoryViewModel(repositoryWithHistory(flow { error("database unavailable") }))

        assertEquals(
            JourneyHistoryUiState.Error,
            viewModel.uiState.first { it != JourneyHistoryUiState.Loading },
        )
    }

    @Test
    fun returningToTheTab_showsTheLastHistoryWhileLoadingAgain() = runTest {
        val entries = listOf(JourneyHistoryEntry(journey, xpEarned = 10))
        var subscriptions = 0
        viewModel = JourneyHistoryViewModel(
            repositoryWithHistory(
                flow {
                    if (subscriptions++ == 0) emit(entries)
                    awaitCancellation()
                },
            ),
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

    private fun repositoryWithHistory(history: Flow<List<JourneyHistoryEntry>>) =
        object : ProgressionRepository by FakeProgressionRepository() {
            override fun observeJourneyHistory() = history
        }
}
