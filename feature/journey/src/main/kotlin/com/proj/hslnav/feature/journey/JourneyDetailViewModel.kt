package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.progression.ProgressionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel(assistedFactory = JourneyDetailViewModel.Factory::class)
class JourneyDetailViewModel @AssistedInject constructor(
    @Assisted journeyId: String,
    progressionRepository: ProgressionRepository,
    @DefaultDispatcher computation: CoroutineDispatcher,
) : ViewModel() {
    // Accepted Journeys never change, but resetting all progress deletes them.
    val uiState: StateFlow<JourneyDetailUiState> = progressionRepository.observeJourneyHistory().map { history ->
        val entry = history.find { it.journey.id == journeyId }
        checkNotNull(entry) { "Journey is not saved." }.toDetail() as JourneyDetailUiState
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey", error)
        emit(JourneyDetailUiState.Error)
    }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), JourneyDetailUiState.Loading)

    @AssistedFactory
    interface Factory {
        fun create(journeyId: String): JourneyDetailViewModel
    }

    private companion object {
        const val StopTimeoutMillis = 5_000L
        val logger: Logger = Logger.getLogger("JourneyDetailViewModel")
    }
}
