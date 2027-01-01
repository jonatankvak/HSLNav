package com.helstop.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.ongoing.droppedRideNotes
import com.helstop.core.data.ongoing.journeyOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Takes the player from the **Ongoing Journey** to its result. The Reward Reveal of an accepted one opens by itself
 * on Explore. Other screens are only left on request, because the Journey Strip tells there what is waiting.
 */
@HiltViewModel
class OngoingJourneyHandoffViewModel @Inject constructor(
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) : ViewModel() {
    private val isResultRequested = MutableStateFlow(false)

    /** Dismissing takes a moment, and the activity can be recreated before it is done. */
    private var revealedJourneyId: String? = null

    /** The player tapped a notification about the **Ongoing Journey**, or asked for its result in the Journey Strip. */
    fun onResultRequested() {
        isResultRequested.value = true
    }

    /**
     * Collect while the app is on screen. Opens the Reward Reveal of an accepted **Journey** once and dismisses its
     * **Ongoing Journey**.
     *
     * @param isExploreShown emits again after every change of the screen.
     */
    suspend fun handOff(
        isExploreShown: Flow<Boolean>,
        openReveal: (journeyId: String, droppedRideNotes: List<String>) -> Unit,
        showExplore: () -> Unit,
    ) {
        combine(
            ongoingJourneyRepository.state,
            isResultRequested,
            isExploreShown.distinctUntilChanged(),
            ::Triple,
        ).collect { (state, isRequested, isOnExplore) ->
            // Keeps the request until it is known what there is to show.
            if (state is OngoingJourneyState.Loading) return@collect
            val journey = state.journeyOrNull
            val phase = journey?.phase
            val accepted = phase as? OngoingJourneyPhase.Ended.Accepted
            when {
                // Its reveal is open, and showing Explore would close it.
                accepted != null && accepted.journeyId == revealedJourneyId -> Unit
                accepted != null && isOnExplore -> {
                    revealedJourneyId = accepted.journeyId
                    openReveal(accepted.journeyId, accepted.droppedRideNotes)
                    viewModelScope.launch { ongoingJourneyRepository.dismiss() }
                }
                // Without a journey its reveal may just have opened, and showing Explore would close it.
                isRequested && journey != null -> showExplore()
            }
            // Otherwise a tap that is not handled yet would be lost.
            if (isRequested) isResultRequested.value = false
        }
    }
}
