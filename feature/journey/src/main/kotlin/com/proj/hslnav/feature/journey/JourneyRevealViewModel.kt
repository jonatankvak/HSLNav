package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.feature.journey.navigation.JourneyRevealDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

sealed interface JourneyRevealUiState {
    data object Loading : JourneyRevealUiState

    data object Error : JourneyRevealUiState

    data class Content(val journey: Journey, val rewards: JourneyRewardSummary) : JourneyRevealUiState
}

@HiltViewModel
class JourneyRevealViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    journeyRepository: JourneyRepository,
    progressionRepository: ProgressionRepository,
) : ViewModel() {
    val uiState: StateFlow<JourneyRevealUiState> = flow<JourneyRevealUiState> {
        val journeyId: String = checkNotNull(savedStateHandle[JourneyRevealDestination::journeyId.name])
        val journey = checkNotNull(journeyRepository.getJourneyById(journeyId)) { "Journey is not saved." }
        emit(JourneyRevealUiState.Content(journey, progressionRepository.summarizeJourneyRewards(journey)))
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey rewards", error)
        emit(JourneyRevealUiState.Error)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, JourneyRevealUiState.Loading)

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyRevealViewModel")
    }
}
