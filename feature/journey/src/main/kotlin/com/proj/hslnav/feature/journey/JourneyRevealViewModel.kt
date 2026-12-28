package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

sealed interface JourneyRevealUiState {
    data object Loading : JourneyRevealUiState

    data object Error : JourneyRevealUiState

    data class Content(
        val journey: Journey,
        val rewards: JourneyRewardSummary,
        val droppedRideNotes: List<String> = emptyList(),
    ) : JourneyRevealUiState
}

@HiltViewModel(assistedFactory = JourneyRevealViewModel.Factory::class)
class JourneyRevealViewModel @AssistedInject constructor(
    @Assisted journeyId: String,
    @Assisted droppedRideNotes: List<String>,
    journeyRepository: JourneyRepository,
    progressionRepository: ProgressionRepository,
    @DefaultDispatcher computation: CoroutineDispatcher,
) : ViewModel() {
    val uiState: StateFlow<JourneyRevealUiState> = flow<JourneyRevealUiState> {
        val journey = checkNotNull(journeyRepository.getJourneyById(journeyId)) { "Journey is not saved." }
        emit(
            JourneyRevealUiState.Content(
                journey = journey,
                rewards = progressionRepository.summarizeJourneyRewards(journey),
                droppedRideNotes = droppedRideNotes,
            ),
        )
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey rewards", error)
        emit(JourneyRevealUiState.Error)
    }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.Lazily, JourneyRevealUiState.Loading)

    @AssistedFactory
    interface Factory {
        fun create(journeyId: String, droppedRideNotes: List<String>): JourneyRevealViewModel
    }

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyRevealViewModel")
    }
}
