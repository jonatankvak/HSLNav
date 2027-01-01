package com.helstop.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.common.coroutines.DefaultDispatcher
import com.helstop.core.common.coroutines.StickyContent
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.JourneyHistoryEntry
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@HiltViewModel(assistedFactory = JourneyDetailViewModel.Factory::class)
class JourneyDetailViewModel @AssistedInject constructor(
    @Assisted private val journeyId: String,
    progressionRepository: ProgressionRepository,
    @DefaultDispatcher computation: CoroutineDispatcher,
) : ViewModel() {
    private val detail = StickyContent<JourneyDetailUiState>(
        scope = viewModelScope,
        initialValue = JourneyDetailUiState.Loading,
        errorState = JourneyDetailUiState.Error,
        onFailure = { error -> logger.log(Level.WARNING, "Could not load journey", error) },
        load = {
            progressionRepository.observeJourneyHistory().map { history ->
                withContext(computation) { history.toUiState() }
            }
        },
    )
    val uiState: StateFlow<JourneyDetailUiState> = detail.state

    fun onRetry() = detail.retry()

    /** Accepted **Journeys** never change, but resetting all progress deletes them, and then nothing may stay. */
    private fun List<JourneyHistoryEntry>.toUiState(): JourneyDetailUiState {
        val entry = find { it.journey.id == journeyId }
        if (entry == null) logger.log(Level.WARNING, "The opened journey is not saved")
        return entry?.toDetail() ?: JourneyDetailUiState.Error
    }

    @AssistedFactory
    interface Factory {
        fun create(journeyId: String): JourneyDetailViewModel
    }

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyDetailViewModel")
    }
}
