package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import com.proj.hslnav.core.testing.fixtures.samplePlayerProgression
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeProgressionRepository(
    initialProgression: PlayerProgression = samplePlayerProgression(),
    private var territories: List<Territory> = sampleHelsinkiTerritories(),
    private var modeStopCatalogs: List<ModeStopCatalog> = emptyList(),
) : ProgressionRepository {
    private val progressionFlow = MutableStateFlow(initialProgression)

    var rewardSummaryProvider: ((Journey) -> JourneyRewardSummary)? = null

    private val _summarizedJourneys = mutableListOf<Journey>()
    val summarizedJourneys: List<Journey>
        get() = _summarizedJourneys.toList()

    fun setProgression(progression: PlayerProgression) {
        progressionFlow.value = progression
    }

    fun setReferenceData(
        territories: List<Territory> = this.territories,
        modeStopCatalogs: List<ModeStopCatalog> = this.modeStopCatalogs,
    ) {
        this.territories = territories
        this.modeStopCatalogs = modeStopCatalogs
    }

    override fun observeProgression(): Flow<PlayerProgression> = progressionFlow.asStateFlow()

    override suspend fun getCurrentProgression(): PlayerProgression = progressionFlow.value

    override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary {
        _summarizedJourneys += journey
        val provider = rewardSummaryProvider
        return if (provider != null) {
            provider(journey)
        } else {
            ProgressionEngine.summarizeJourneyRewards(
                priorJourneys = emptyList(),
                acceptedJourney = journey,
                territories = territories,
                modeStopCatalogs = modeStopCatalogs,
            )
        }
    }
}
