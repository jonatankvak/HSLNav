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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

sealed interface JourneyHistoryUiState {
    data object Loading : JourneyHistoryUiState

    data object Error : JourneyHistoryUiState

    data class Content(val entries: List<JourneyHistoryEntry>) : JourneyHistoryUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class JourneyHistoryViewModel internal constructor(
    progressionRepository: ProgressionRepository,
    computation: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        progressionRepository: ProgressionRepository,
    ) : this(progressionRepository, Dispatchers.Default)

    private val retryTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    // Keeps the last history while the tab is hidden or if loading fails. Retrying or reopening reloads.
    val uiState: StateFlow<JourneyHistoryUiState> = retryTrigger
        .onStart { emit(Unit) }
        .flatMapLatest {
            progressionRepository.observeJourneyHistory()
                .map<_, JourneyHistoryUiState>(JourneyHistoryUiState::Content)
                .flowOn(computation)
                .catch { error ->
                    logger.log(Level.WARNING, "Could not load journey history", error)
                    if (!hasContent()) emit(JourneyHistoryUiState.Error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), JourneyHistoryUiState.Loading)

    fun onRetry() {
        retryTrigger.tryEmit(Unit)
    }

    private fun hasContent(): Boolean = uiState.value is JourneyHistoryUiState.Content

    private companion object {
        const val StopTimeoutMillis = 5_000L
        val logger: Logger = Logger.getLogger("JourneyHistoryViewModel")
    }
}
