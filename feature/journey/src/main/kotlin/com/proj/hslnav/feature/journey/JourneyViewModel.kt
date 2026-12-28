package com.proj.hslnav.feature.journey

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.SimulatedJourney
import com.proj.hslnav.core.model.TransitMode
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
class JourneyViewModel internal constructor(
    private val savedStateHandle: SavedStateHandle,
    simulatedJourneyId: String?,
    simulatedJourneySource: BundledSimulatedJourneyAssetSource,
    private val journeyRepository: JourneyRepository,
) : ViewModel() {
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        simulatedJourneySource: BundledSimulatedJourneyAssetSource,
        journeyRepository: JourneyRepository,
    ) : this(
        savedStateHandle = savedStateHandle,
        simulatedJourneyId = runCatching {
            savedStateHandle.toRoute<JourneyDestination>().simulatedJourneyId
        }.getOrNull(),
        simulatedJourneySource = simulatedJourneySource,
        journeyRepository = journeyRepository,
    )

    // Fixed for the whole journey, also after process death, so it can only be saved once.
    private val journeyId: String =
        savedStateHandle[JourneyIdKey] ?: UUID.randomUUID().toString().also { savedStateHandle[JourneyIdKey] = it }
    private val startedAtEpochMillis: Long =
        savedStateHandle[StartedAtKey] ?: System.currentTimeMillis().also { savedStateHandle[StartedAtKey] = it }

    private val _uiState = MutableStateFlow(JourneyUiState(NoSimulatedJourney, isLoading = true))
    val uiState: StateFlow<JourneyUiState> = _uiState.asStateFlow()

    private val playback = viewModelScope.launch {
        val loaded = loadUiState(simulatedJourneyId, simulatedJourneySource)
        // The process may have died after the save but before the reveal opened.
        val isAlreadySaved = loaded.isReady && journeyRepository.getJourneyById(journeyId) != null
        _uiState.value = loaded.copy(acceptedJourneyId = journeyId.takeIf { isAlreadySaved })
        if (loaded.isReady && !isAlreadySaved && !loaded.isFinished) play()
    }

    private suspend fun loadUiState(
        simulatedJourneyId: String?,
        simulatedJourneySource: BundledSimulatedJourneyAssetSource,
    ): JourneyUiState {
        val matchedJourney = simulatedJourneyId?.let { id ->
            simulatedJourneySource.getSimulatedJourneys().firstOrNull { it.id == id }
        }
        if (matchedJourney == null) {
            return JourneyUiState(
                simulatedJourney = NoSimulatedJourney,
                isJourneyUnavailable = true,
            )
        }
        val maxIndex = matchedJourney.path.lastIndex.coerceAtLeast(0)
        return JourneyUiState(
            simulatedJourney = matchedJourney,
            pathIndex = (savedStateHandle[PathIndexKey] ?: 0).coerceIn(0, maxIndex),
            isFinished = savedStateHandle[IsFinishedKey] ?: false,
            deselectedStopIds = savedStateHandle.get<ArrayList<String>>(DeselectedStopIdsKey).orEmpty().toSet(),
        )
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
        if (!uiState.value.isReady) return
        _uiState.update { it.copy(isFinished = true) }
        savedStateHandle[IsFinishedKey] = true
    }

    fun onFinishNow() {
        if (!uiState.value.isReady) return
        playback.cancel()
        finish()
    }

    fun onStopKeptChange(stopId: String, isKept: Boolean) {
        if (uiState.value.isSaving || !uiState.value.isReady) return
        _uiState.update {
            it.copy(deselectedStopIds = if (isKept) it.deselectedStopIds - stopId else it.deselectedStopIds + stopId)
        }
        savedStateHandle[DeselectedStopIdsKey] = ArrayList(uiState.value.deselectedStopIds)
    }

    fun onAccept() {
        val state = uiState.value
        val cannotAccept = !state.isReady ||
            state.isSaving ||
            state.acceptedJourneyId != null ||
            state.keptStops.isEmpty()
        if (cannotAccept) return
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

        val NoSimulatedJourney = SimulatedJourney(
            id = "",
            title = "",
            description = "",
            mode = TransitMode.OTHER,
            stops = emptyList(),
            path = emptyList(),
        )
    }
}
