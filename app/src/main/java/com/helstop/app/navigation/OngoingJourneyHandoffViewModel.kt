package com.helstop.app.navigation

import androidx.lifecycle.ViewModel
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.ongoing.journeyOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Takes the player to Explore when they tap a notification about the **Ongoing Journey** or ask
 * for its result in the Journey Strip on another tab. On Explore itself, the Reward Panel and the
 * Journey Strip appear without leaving the tab.
 */
@HiltViewModel
class OngoingJourneyHandoffViewModel @Inject constructor(
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) : ViewModel() {
    private val isResultRequested = MutableStateFlow(false)

    /** The player tapped a notification about the **Ongoing Journey**, or asked for its result in the Journey Strip. */
    fun onResultRequested() {
        isResultRequested.value = true
    }

    /** Collect while the app is on screen. Navigates to Explore once per request while a journey exists. */
    suspend fun handOff(
        showExplore: () -> Unit,
    ) {
        combine(
            ongoingJourneyRepository.state,
            isResultRequested,
            ::Pair,
        ).collect { (state, isRequested) ->
            // Keeps the request until it is known what there is to show.
            if (state is OngoingJourneyState.Loading) return@collect
            if (isRequested) {
                if (state.journeyOrNull != null) showExplore()
                isResultRequested.value = false
            }
        }
    }
}
