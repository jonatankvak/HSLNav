package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.JourneyHistoryEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface JourneyHistoryUiState {
    data object Loading : JourneyHistoryUiState

    data object Error : JourneyHistoryUiState

    data class Content(val entries: List<JourneyHistoryEntry>) : JourneyHistoryUiState
}

@HiltViewModel
class JourneyHistoryViewModel internal constructor(
    progressionRepository: ProgressionRepository,
    computation: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        progressionRepository: ProgressionRepository,
    ) : this(progressionRepository, Dispatchers.Default)

    // Keeps the last history while the tab is hidden or if loading fails. Opening the tab loads again.
    val uiState: StateFlow<JourneyHistoryUiState> = progressionRepository.observeJourneyHistory()
        .map<_, JourneyHistoryUiState>(JourneyHistoryUiState::Content)
        .flowOn(computation)
        .catch { error ->
            logger.log(Level.WARNING, "Could not load journey history", error)
            if (!hasContent()) emit(JourneyHistoryUiState.Error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), JourneyHistoryUiState.Loading)

    private fun hasContent(): Boolean = uiState.value is JourneyHistoryUiState.Content

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyHistoryViewModel")
    }
}
