package com.helstop.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.common.coroutines.DefaultDispatcher
import com.helstop.core.common.coroutines.StickyContent
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.JourneyHistoryEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@HiltViewModel
class JourneyHistoryViewModel @Inject constructor(
    progressionRepository: ProgressionRepository,
    @DefaultDispatcher computation: CoroutineDispatcher,
) : ViewModel() {
    private val history = StickyContent<JourneyHistoryUiState>(
        scope = viewModelScope,
        initialValue = JourneyHistoryUiState.Loading,
        errorState = JourneyHistoryUiState.Error,
        onFailure = { error -> logger.log(Level.WARNING, "Could not load journey history", error) },
        load = {
            progressionRepository.observeJourneyHistory().map { entries ->
                withContext(computation) {
                    JourneyHistoryUiState.Content(entries.map(JourneyHistoryEntry::toHistoryItem))
                }
            }
        },
    )
    val uiState: StateFlow<JourneyHistoryUiState> = history.state

    fun onRetry() = history.retry()

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyHistoryViewModel")
    }
}
