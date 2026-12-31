package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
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
    progressionRepository: ProgressionRepository,
) : ViewModel() {
    val uiState: StateFlow<JourneyRevealUiState> = flow<JourneyRevealUiState> {
        val reveal = checkNotNull(progressionRepository.getJourneyReveal(journeyId)) { "Journey is not saved." }
        emit(
            JourneyRevealUiState.Content(
                journey = reveal.journey,
                rewards = reveal.rewards,
                droppedRideNotes = droppedRideNotes,
            ),
        )
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey rewards", error)
        emit(JourneyRevealUiState.Error)
    }.stateIn(viewModelScope, SharingStarted.Lazily, JourneyRevealUiState.Loading)

    @AssistedFactory
    interface Factory {
        fun create(journeyId: String, droppedRideNotes: List<String>): JourneyRevealViewModel
    }

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyRevealViewModel")
    }
}
