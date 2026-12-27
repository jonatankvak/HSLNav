package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.feature.journey.navigation.JourneyDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class JourneyDetailViewModel internal constructor(
    journeyIdProvider: () -> String,
    progressionRepository: ProgressionRepository,
    computation: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        progressionRepository: ProgressionRepository,
    ) : this(
        journeyIdProvider = { savedStateHandle.toRoute<JourneyDetailDestination>().journeyId },
        progressionRepository = progressionRepository,
        computation = Dispatchers.Default,
    )

    // Accepted Journeys never change, so one read is enough.
    val uiState: StateFlow<JourneyDetailUiState> = flow<JourneyDetailUiState> {
        val journeyId = journeyIdProvider()
        val entry = progressionRepository.observeJourneyHistory().first().find { it.journey.id == journeyId }
        emit(checkNotNull(entry) { "Journey is not saved." }.toDetail())
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey", error)
        emit(JourneyDetailUiState.Error)
    }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.Lazily, JourneyDetailUiState.Loading)

    private companion object {
        val logger: Logger = Logger.getLogger("JourneyDetailViewModel")
    }
}
