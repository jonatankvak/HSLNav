package com.helstop.app.strip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.data.ongoing.PlayerLocationStatus
import com.helstop.core.data.ongoing.journeyOrNull
import com.helstop.core.data.ongoing.status
import com.helstop.core.location.LocationRepository
import com.helstop.core.location.LocationState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One for the whole app, so that the Journey Strip stays as it is when the player opens another tab. */
@HiltViewModel
class JourneyStripViewModel @Inject constructor(
    private val ongoingJourneyRepository: OngoingJourneyRepository,
    private val locationRepository: LocationRepository,
) : ViewModel() {
    private val view = MutableStateFlow(JourneyStripView.COLLAPSED)

    /** Without the permission Android does not let the journey be tracked, so the journey itself cannot tell. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val isLocationAllowed: Flow<Boolean> = ongoingJourneyRepository.state
        .map { it.journeyOrNull?.phase is OngoingJourneyPhase.Tracking }
        .distinctUntilChanged()
        .flatMapLatest { isTracking ->
            if (isTracking) {
                locationRepository.observeLocation().map {
                    it != LocationState.PermissionRequired
                }.onStart { emit(true) }
            } else {
                flowOf(true)
            }
        }
        .distinctUntilChanged()

    /** Null without an **Ongoing Journey**. */
    val uiState: StateFlow<JourneyStripUiState?> = combine(
        ongoingJourneyRepository.state,
        isLocationAllowed,
        view,
    ) { state, isAllowed, chosen ->
        val journey = state.journeyOrNull
            ?.let { if (isAllowed) it else it.copy(location = PlayerLocationStatus.PERMISSION_REQUIRED) }
        val uiState = journey?.toUiState(chosen)
        // Otherwise what the player opened earlier would open again by itself.
        val shown = uiState?.view ?: JourneyStripView.COLLAPSED
        if (shown != chosen) view.compareAndSet(chosen, shown)
        uiState
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun onAction(action: JourneyStripEvent.Action) {
        when (action) {
            JourneyStripEvent.Expand -> view.value = JourneyStripView.EXPANDED
            JourneyStripEvent.Collapse -> view.value = JourneyStripView.COLLAPSED
            JourneyStripEvent.Finish ->
                if (uiState.value?.finishWarning != null) {
                    view.value = JourneyStripView.FINISH_WARNING
                } else {
                    finish()
                }
            JourneyStripEvent.FinishAnyway -> finish()
            is JourneyStripEvent.Answer -> viewModelScope.launch {
                ongoingJourneyRepository.answer(action.question.rideStartedAtEpochMillis, action.choice)
            }
            JourneyStripEvent.Dismiss -> viewModelScope.launch { ongoingJourneyRepository.dismiss() }
        }
    }

    fun onRefreshLocation() = locationRepository.refresh()

    private fun finish() {
        viewModelScope.launch { ongoingJourneyRepository.finish() }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

enum class JourneyStripView { COLLAPSED, EXPANDED, FINISH_WARNING }

/** @property view always fits the [status]. Only a journey on its way can be anything but collapsed. */
data class JourneyStripUiState(
    val startedAtEpochMillis: Long,
    val status: OngoingJourneyStatus,
    val view: JourneyStripView = JourneyStripView.COLLAPSED,
) {
    internal val finishWarning get() = (status as? OngoingJourneyStatus.Riding)?.finishWarning
}

private fun OngoingJourney.toUiState(chosen: JourneyStripView): JourneyStripUiState {
    val uiState = JourneyStripUiState(startedAtEpochMillis, status)
    val fits = when (chosen) {
        JourneyStripView.COLLAPSED -> true
        JourneyStripView.EXPANDED -> uiState.status is OngoingJourneyStatus.Moving
        JourneyStripView.FINISH_WARNING -> uiState.finishWarning != null
    }
    return if (fits) uiState.copy(view = chosen) else uiState
}
