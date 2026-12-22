package com.proj.hslnav.feature.journey

import androidx.lifecycle.ViewModel
import com.proj.hslnav.core.data.simulated.BundledSimulatedJourneyAssetSource
import com.proj.hslnav.core.model.SimulatedJourney
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class StartJourneyViewModel @Inject constructor(
    simulatedJourneySource: BundledSimulatedJourneyAssetSource,
) : ViewModel() {
    val simulatedJourneys: List<SimulatedJourney> = simulatedJourneySource.simulatedJourneys
}
