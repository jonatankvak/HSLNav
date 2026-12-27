package com.proj.hslnav.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.attribution.DataAttributionRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.recording.FieldRecorder
import com.proj.hslnav.core.data.recording.FieldRecorderStatus
import com.proj.hslnav.core.data.recording.NoOpFieldRecorder
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.TransitDataFreshness
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.logging.Level
import java.util.logging.Logger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    data object Error : ProfileUiState

    data class Content(val progression: PlayerProgression) : ProfileUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel internal constructor(
    progressionRepository: ProgressionRepository,
    private val journeyRepository: JourneyRepository,
    dataAttributionRepository: DataAttributionRepository,
    computation: CoroutineDispatcher,
    private val fieldRecorder: FieldRecorder = NoOpFieldRecorder,
) : ViewModel() {
    @Inject
    constructor(
        progressionRepository: ProgressionRepository,
        journeyRepository: JourneyRepository,
        dataAttributionRepository: DataAttributionRepository,
        fieldRecorder: FieldRecorder,
    ) : this(
        progressionRepository = progressionRepository,
        journeyRepository = journeyRepository,
        dataAttributionRepository = dataAttributionRepository,
        computation = Dispatchers.Default,
        fieldRecorder = fieldRecorder,
    )

    private val retryTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    // Keeps the last progress while the tab is hidden or if loading fails. Retrying or reopening reloads.
    val uiState: StateFlow<ProfileUiState> = retryTrigger
        .onStart { emit(Unit) }
        .flatMapLatest {
            progressionRepository.observeProgression()
                .map<_, ProfileUiState>(ProfileUiState::Content)
                .flowOn(computation)
                .catch { error ->
                    logger.log(Level.WARNING, "Could not load progress", error)
                    if (!hasContent()) emit(ProfileUiState.Error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), ProfileUiState.Loading)

    val dataFreshness: StateFlow<TransitDataFreshness?> = retryTrigger
        .onStart { emit(Unit) }
        .flatMapLatest {
            dataAttributionRepository.observeTransitDataFreshness()
                .catch { error ->
                    logger.log(Level.WARNING, "Could not load transit data freshness", error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), null)

    private val _resetFailed = MutableStateFlow(false)
    val resetFailed: StateFlow<Boolean> = _resetFailed.asStateFlow()

    private val _isResetting = MutableStateFlow(false)
    val isResetting: StateFlow<Boolean> = _isResetting.asStateFlow()

    val fieldRecorderStatus: StateFlow<FieldRecorderStatus> = fieldRecorder.status

    private val _isDeletingRecordings = MutableStateFlow(false)
    val isDeletingRecordings: StateFlow<Boolean> = _isDeletingRecordings.asStateFlow()

    private val _deleteRecordingsFailed = MutableStateFlow(false)
    val deleteRecordingsFailed: StateFlow<Boolean> = _deleteRecordingsFailed.asStateFlow()

    fun onRetry() {
        retryTrigger.tryEmit(Unit)
    }

    fun onToggleFieldRecording(enabled: Boolean) {
        fieldRecorder.setEnabled(enabled)
    }

    fun onDeleteRecordings() {
        if (!_isDeletingRecordings.compareAndSet(expect = false, update = true)) return
        _deleteRecordingsFailed.value = false
        viewModelScope.launch {
            try {
                val result = fieldRecorder.deleteAllRecordings()
                _deleteRecordingsFailed.value = result.isFailure
            } finally {
                _isDeletingRecordings.value = false
            }
        }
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

    private fun hasContent(): Boolean = uiState.value is ProfileUiState.Content

    private companion object {
        const val StopTimeoutMillis = 5_000L
        val logger: Logger = Logger.getLogger("ProfileViewModel")
    }
}
