package com.proj.hslnav.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.data.ongoing.explanationText
import com.proj.hslnav.core.data.ongoing.journeyOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Takes the player from the **Ongoing Journey** to the screen that shows its result, whichever screen is open. An
 * accepted one opens its Reward Reveal. Explore shows everything else, such as an open question or why no **Ride**
 * was verified.
 */
@HiltViewModel
class OngoingJourneyHandoffViewModel @Inject constructor(
    private val ongoingJourneyRepository: OngoingJourneyRepository,
) : ViewModel() {
    private val isResultRequested = MutableStateFlow(false)

    /** Dismissing takes a moment, and the activity can be recreated before it is done. */
    private var revealedJourneyId: String? = null

    /** Shown on the tabs other than Explore, which shows the question or the result itself. */
    val prompt: StateFlow<OngoingJourneyPrompt?> = ongoingJourneyRepository.state
        .map { it.journeyOrNull?.promptOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** The player tapped a notification about the **Ongoing Journey**, or its [prompt]. */
    fun onResultRequested() {
        isResultRequested.value = true
    }

    /**
     * Collect while the app is on screen. Opens the Reward Reveal of an accepted **Journey** once and dismisses its
     * **Ongoing Journey**.
     */
    suspend fun handOff(
        openReveal: (journeyId: String, droppedRideNotes: List<String>) -> Unit,
        showExplore: () -> Unit,
    ) {
        combine(ongoingJourneyRepository.state, isResultRequested, ::Pair).collect { (state, isRequested) ->
            // Keeps the request until it is known what there is to show.
            if (state is OngoingJourneyState.Loading) return@collect
            val journey = state.journeyOrNull
            val acceptedJourneyId = journey?.acceptedJourneyId?.takeIf { journey.phase == OngoingJourneyPhase.ENDED }
            when {
                acceptedJourneyId != null -> if (acceptedJourneyId != revealedJourneyId) {
                    revealedJourneyId = acceptedJourneyId
                    openReveal(acceptedJourneyId, journey.rejected.map { it.explanationText() }.distinct())
                    viewModelScope.launch { ongoingJourneyRepository.dismiss() }
                }
                // Without a journey its reveal may just have opened, and showing Explore would close it.
                isRequested && journey != null -> showExplore()
            }
            // Otherwise a tap that is not handled yet would be lost.
            if (isRequested) isResultRequested.value = false
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
