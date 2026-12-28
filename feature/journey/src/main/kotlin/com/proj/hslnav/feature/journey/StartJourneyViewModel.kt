package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.SimulatedJourney
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class StartJourneyViewModel @Inject constructor(
    simulatedJourneySource: BundledSimulatedJourneyAssetSource,
) : ViewModel() {
    val simulatedJourneys: StateFlow<List<SimulatedJourney>> =
        flow { emit(simulatedJourneySource.getSimulatedJourneys()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(StopTimeoutMillis), emptyList())

    private companion object {
        const val StopTimeoutMillis = 5_000L
    }
}
