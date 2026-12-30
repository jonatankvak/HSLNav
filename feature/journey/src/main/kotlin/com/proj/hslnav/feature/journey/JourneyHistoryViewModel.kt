package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.StickyContent
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.JourneyHistoryEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

sealed interface JourneyHistoryUiState {
    data object Loading : JourneyHistoryUiState

    data object Error : JourneyHistoryUiState

    data class Content(val entries: List<JourneyHistoryEntry>) : JourneyHistoryUiState
}

@HiltViewModel
class JourneyHistoryViewModel @Inject constructor(
    progressionRepository: ProgressionRepository,
) : ViewModel() {
    private val history = StickyContent<JourneyHistoryUiState>(
        scope = viewModelScope,
        initialValue = JourneyHistoryUiState.Loading,
        errorState = JourneyHistoryUiState.Error,
        onFailure = { error -> logger.log(Level.WARNING, "Could not load journey history", error) },
        load = { progressionRepository.observeJourneyHistory().map(JourneyHistoryUiState::Content) },
    )
    val uiState: StateFlow<JourneyHistoryUiState> = history.state

    fun onRetry() = history.retry()

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyHistoryViewModel")
    }
}
