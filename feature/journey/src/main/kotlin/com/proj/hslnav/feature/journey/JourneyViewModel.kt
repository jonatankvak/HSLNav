package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.feature.journey.navigation.JourneyDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class JourneyViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    simulatedJourneySource: BundledSimulatedJourneyAssetSource,
    private val journeyRepository: JourneyRepository,
) : ViewModel() {
    // Fixed for the whole journey, also after process death, so it can only be saved once.
    private val journeyId: String =
        savedStateHandle[JourneyIdKey] ?: UUID.randomUUID().toString().also { savedStateHandle[JourneyIdKey] = it }
    private val startedAtEpochMillis: Long =
        savedStateHandle[StartedAtKey] ?: System.currentTimeMillis().also { savedStateHandle[StartedAtKey] = it }

    private val _uiState = MutableStateFlow(
        JourneyUiState(
            simulatedJourney = simulatedJourneySource.simulatedJourneys.first {
                it.id == savedStateHandle[JourneyDestination::simulatedJourneyId.name]
            },
            pathIndex = savedStateHandle[PathIndexKey] ?: 0,
            isFinished = savedStateHandle[IsFinishedKey] ?: false,
            deselectedStopIds = savedStateHandle.get<ArrayList<String>>(DeselectedStopIdsKey).orEmpty().toSet(),
        ),
    )
    val uiState: StateFlow<JourneyUiState> = _uiState.asStateFlow()

    private val playback = viewModelScope.launch {
        // The process may have died after the save but before the reveal opened.
        if (journeyRepository.getJourneyById(journeyId) != null) {
            _uiState.update { it.copy(acceptedJourneyId = journeyId) }
        } else if (!uiState.value.isFinished) {
            play()
        }
    }

    private suspend fun play() {
        while (uiState.value.pathIndex < uiState.value.simulatedJourney.path.lastIndex) {
            delay(PathPointIntervalMillis)
            _uiState.update { it.copy(pathIndex = it.pathIndex + 1) }
            savedStateHandle[PathIndexKey] = uiState.value.pathIndex
        }
        finish()
    }

    private fun finish() {
        _uiState.update { it.copy(isFinished = true) }
        savedStateHandle[IsFinishedKey] = true
    }

    fun onFinishNow() {
        playback.cancel()
        finish()
    }

    fun onStopKeptChange(stopId: String, isKept: Boolean) {
        if (uiState.value.isSaving) return
        _uiState.update {
            it.copy(deselectedStopIds = if (isKept) it.deselectedStopIds - stopId else it.deselectedStopIds + stopId)
        }
        savedStateHandle[DeselectedStopIdsKey] = ArrayList(uiState.value.deselectedStopIds)
    }

    fun onAccept() {
        val state = uiState.value
        if (state.isSaving || state.acceptedJourneyId != null || state.keptStops.isEmpty()) return
        _uiState.update { it.copy(isSaving = true, saveFailed = false) }
        viewModelScope.launch {
            val result = journeyRepository.saveAcceptedJourney(state.toJourney(journeyId, startedAtEpochMillis))
            // After process death the journey may already be saved, and saving it again fails.
            val isSaved = result.isSuccess || journeyRepository.getJourneyById(journeyId) != null
            _uiState.update {
                it.copy(
                    isSaving = false,
                    saveFailed = !isSaved,
                    acceptedJourneyId = journeyId.takeIf { isSaved },
                )
            }
        }
    }

    private companion object {
        const val JourneyIdKey = "journeyId"
        const val StartedAtKey = "startedAt"
        const val PathIndexKey = "pathIndex"
        const val IsFinishedKey = "isFinished"
        const val DeselectedStopIdsKey = "deselectedStopIds"
    }
}
