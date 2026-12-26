package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.progression.ProgressionEngine
import com.proj.hslnav.core.data.progression.ProgressionRepository
import com.proj.hslnav.core.data.progression.deriveJourneyHistory
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.ModeStopCatalog
import com.proj.hslnav.core.model.PlayerProgression
import com.proj.hslnav.core.model.Territory
import com.proj.hslnav.core.testing.fixtures.sampleHelsinkiTerritories
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class FakeProgressionRepository(
    initialJourneys: List<Journey> = emptyList(),
    initialProgression: PlayerProgression? = null,
    territories: List<Territory> = sampleHelsinkiTerritories(),
    modeStopCatalogs: List<ModeStopCatalog> = emptyList(),
) : ProgressionRepository {
    private val lock = Any()
    private var journeys: List<Journey> = initialJourneys.toList()
    private var territories: List<Territory> = territories.toList()
    private var modeStopCatalogs: List<ModeStopCatalog> = modeStopCatalogs.toList()
    private var hasExplicitProgression: Boolean = initialProgression != null

    private val progressionFlow = MutableStateFlow(
        initialProgression ?: ProgressionEngine.derive(
            journeys = this.journeys,
            territories = this.territories,
            modeStopCatalogs = this.modeStopCatalogs,
        ),
    )

    @Volatile
    var rewardSummaryProvider: ((Journey) -> JourneyRewardSummary)? = null

    private val _summarizedJourneys = mutableListOf<Journey>()
    val summarizedJourneys: List<Journey>
        get() = synchronized(lock) { _summarizedJourneys.toList() }

    fun setJourneys(journeys: List<Journey>) {
        synchronized(lock) {
            this.journeys = journeys.toList()
            hasExplicitProgression = false
            progressionFlow.value = ProgressionEngine.derive(
                journeys = this.journeys,
                territories = territories,
                modeStopCatalogs = modeStopCatalogs,
            )
        }
    }

    fun setProgression(progression: PlayerProgression) {
        synchronized(lock) {
            hasExplicitProgression = true
            progressionFlow.value = progression
        }
    }

    fun setReferenceData(
        territories: List<Territory>? = null,
        modeStopCatalogs: List<ModeStopCatalog>? = null,
    ) {
        synchronized(lock) {
            if (territories != null) {
                this.territories = territories.toList()
            }
            if (modeStopCatalogs != null) {
                this.modeStopCatalogs = modeStopCatalogs.toList()
            }
            if (!hasExplicitProgression) {
                progressionFlow.value = ProgressionEngine.derive(
                    journeys = journeys,
                    territories = this.territories,
                    modeStopCatalogs = this.modeStopCatalogs,
                )
            }
        }
    }

    override fun observeProgression(): Flow<PlayerProgression> = progressionFlow.asStateFlow()

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> = progressionFlow.map {
        synchronized(lock) { deriveJourneyHistory(journeys, territories) }
    }

    override suspend fun getCurrentProgression(): PlayerProgression = progressionFlow.value

    override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary {
        val snapshot = synchronized(lock) {
            _summarizedJourneys += journey
            RewardDerivationSnapshot(
                priorJourneys = journeys.filter { existing ->
                    existing.id != journey.id && Journey.ChronologicalOrder.compare(existing, journey) < 0
                },
                territories = territories,
                modeStopCatalogs = modeStopCatalogs,
            )
        }
        val provider = rewardSummaryProvider
        return if (provider != null) {
            provider(journey)
        } else {
            ProgressionEngine.summarizeJourneyRewards(
                priorJourneys = snapshot.priorJourneys,
                acceptedJourney = journey,
                territories = snapshot.territories,
                modeStopCatalogs = snapshot.modeStopCatalogs,
            )
        }
    }

    private data class RewardDerivationSnapshot(
        val priorJourneys: List<Journey>,
        val territories: List<Territory>,
        val modeStopCatalogs: List<ModeStopCatalog>,
    )
}
