package com.proj.hslnav.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.common.coroutines.StickyContent
import com.proj.hslnav.core.data.attribution.DataAttributionRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitDataFreshness
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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
    dataAttributionRepository: DataAttributionRepository,
) : ViewModel() {
    private val progress = StickyContent<ProfileUiState>(
        scope = viewModelScope,
        initialValue = ProfileUiState.Loading,
        errorState = ProfileUiState.Error,
        onFailure = { error -> logger.log(Level.WARNING, "Could not load progress", error) },
        load = { progressionRepository.observeProgression().map(ProfileUiState::Content) },
    )
    val uiState: StateFlow<ProfileUiState> = progress.state

    private val transitDataFreshness = StickyContent<TransitDataFreshness?>(
        scope = viewModelScope,
        initialValue = null,
        onFailure = { error -> logger.log(Level.WARNING, "Could not load transit data freshness", error) },
        load = { dataAttributionRepository.observeTransitDataFreshness() },
    )
    val dataFreshness: StateFlow<TransitDataFreshness?> = transitDataFreshness.state

    private val _resetFailed = MutableStateFlow(false)
    val resetFailed: StateFlow<Boolean> = _resetFailed.asStateFlow()

    private val _isResetting = MutableStateFlow(false)
    val isResetting: StateFlow<Boolean> = _isResetting.asStateFlow()

    fun onRetry() {
        progress.retry()
        transitDataFreshness.retry()
    }

    fun onResetProgress() {
        if (!_isResetting.compareAndSet(expect = false, update = true)) return
        _resetFailed.value = false
        viewModelScope.launch {
            try {
                val result = journeyRepository.resetAllJourneys()
                _resetFailed.value = result.isFailure
                // Loading may have failed earlier and left old progress on screen, so load it again.
                if (result.isSuccess) onRetry()
            } finally {
                _isResetting.value = false
            }
        }
    }

    private companion object {
        val logger: Logger = Logger.getLogger("ProfileViewModel")
    }
}
