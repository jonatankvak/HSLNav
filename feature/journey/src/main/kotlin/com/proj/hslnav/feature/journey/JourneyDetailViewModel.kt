package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.feature.journey.navigation.JourneyDetailDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
        @DefaultDispatcher computation: CoroutineDispatcher,
    ) : this(
        journeyIdProvider = { savedStateHandle.toRoute<JourneyDetailDestination>().journeyId },
        progressionRepository = progressionRepository,
        computation = computation,
    )

    // Accepted Journeys never change, but resetting all progress deletes them.
    val uiState: StateFlow<JourneyDetailUiState> = progressionRepository.observeJourneyHistory().map { history ->
        val journeyId = journeyIdProvider()
        val entry = history.find { it.journey.id == journeyId }
        checkNotNull(entry) { "Journey is not saved." }.toDetail() as JourneyDetailUiState
    }.catch { error ->
        logger.log(Level.WARNING, "Could not load journey", error)
        emit(JourneyDetailUiState.Error)
    }
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), JourneyDetailUiState.Loading)

    private companion object {
        const val StopTimeoutMillis = 5_000L
        val logger: Logger = Logger.getLogger("JourneyDetailViewModel")
    }
}
