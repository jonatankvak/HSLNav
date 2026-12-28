package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.feature.journey.navigation.JourneyRevealDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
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

@HiltViewModel
class JourneyRevealViewModel internal constructor(
    journeyIdProvider: () -> String,
    droppedRideNotesProvider: () -> List<String>,
    journeyRepository: JourneyRepository,
    progressionRepository: ProgressionRepository,
    computation: CoroutineDispatcher,
) : ViewModel() {
    internal constructor(
        journeyIdProvider: () -> String,
        journeyRepository: JourneyRepository,
        progressionRepository: ProgressionRepository,
        computation: CoroutineDispatcher,
    ) : this(
        journeyIdProvider = journeyIdProvider,
        droppedRideNotesProvider = { emptyList() },
        journeyRepository = journeyRepository,
        progressionRepository = progressionRepository,
        computation = computation,
    )

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        journeyRepository: JourneyRepository,
        progressionRepository: ProgressionRepository,
        @DefaultDispatcher computation: CoroutineDispatcher,
    ) : this(
        journeyIdProvider = { savedStateHandle.toRoute<JourneyRevealDestination>().journeyId },
        droppedRideNotesProvider = { savedStateHandle.toRoute<JourneyRevealDestination>().droppedRideNotes },
        journeyRepository = journeyRepository,
        progressionRepository = progressionRepository,
        computation = computation,
    )

    val uiState: StateFlow<JourneyRevealUiState> = flow<JourneyRevealUiState> {
        val journeyId = journeyIdProvider()
        val droppedNotes = droppedRideNotesProvider()
        val journey = checkNotNull(journeyRepository.getJourneyById(journeyId)) { "Journey is not saved." }
        emit(
            JourneyRevealUiState.Content(
                journey = journey,
                rewards = progressionRepository.summarizeJourneyRewards(journey),
                droppedRideNotes = droppedNotes,
            ),
        )
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey rewards", error)
        emit(JourneyRevealUiState.Error)
    }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.Lazily, JourneyRevealUiState.Loading)

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyRevealViewModel")
    }
}
