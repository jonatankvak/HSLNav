package com.proj.hslnav.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.PlayerProgression
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    data object Error : ProfileUiState

    data class Content(val progression: PlayerProgression) : ProfileUiState
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    progressionRepository: ProgressionRepository,
    private val journeyRepository: JourneyRepository,
) : ViewModel() {
    // Keeps the last progress while the tab is hidden or if loading fails. Opening the tab loads again.
    val uiState: StateFlow<ProfileUiState> = progressionRepository.observeProgression()
        .map<_, ProfileUiState>(ProfileUiState::Content)
        .flowOn(Dispatchers.Default)
        .catch { error ->
            logger.log(Level.WARNING, "Could not load progress", error)
            if (!hasContent()) emit(ProfileUiState.Error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), ProfileUiState.Loading)

    private val _resetFailed = MutableStateFlow(false)
    val resetFailed: StateFlow<Boolean> = _resetFailed.asStateFlow()

    fun onResetProgress() {
        viewModelScope.launch {
            _resetFailed.value = journeyRepository.resetAllJourneys().isFailure
        }
    }

    private fun hasContent(): Boolean = uiState.value is ProfileUiState.Content

    private companion object {
        val logger: Logger = Logger.getLogger("ProfileViewModel")
    }
}
