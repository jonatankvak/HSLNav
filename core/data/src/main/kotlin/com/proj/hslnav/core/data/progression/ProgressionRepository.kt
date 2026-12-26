package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.PlayerProgression
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface ProgressionRepository {
    fun observeProgression(): Flow<PlayerProgression>

    /** Every accepted Journey, newest first, with the XP it earned. */
    fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>>

    suspend fun getCurrentProgression(): PlayerProgression

    /**
     * Derives the reward delta for [journey] against all accepted journeys strictly preceding it
     * in chronological order ([ProgressionEngine.JourneyOrder]). Idempotent whether called before
     * [JourneyRepository.saveAcceptedJourney] (review preview) or after saving (reward reveal).
     */
    suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary
}

@Singleton
class DefaultProgressionRepository @Inject constructor(
    private val journeyRepository: JourneyRepository,
    private val territoryRepository: TerritoryRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
) : ProgressionRepository {
    override fun observeProgression(): Flow<PlayerProgression> =
        combine(
            journeyRepository.observeJourneys(),
            modeStopCatalogRepository.observeModeStopCatalogs(),
        ) { journeys, modeStopCatalogs ->
            ProgressionEngine.derive(
                journeys = journeys,
                territories = territoryRepository.getTerritories(),
                modeStopCatalogs = modeStopCatalogs,
            )
        }

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> =
        journeyRepository.observeJourneys().map { journeys ->
            deriveJourneyHistory(journeys, territoryRepository.getTerritories())
        }

    override suspend fun getCurrentProgression(): PlayerProgression =
        observeProgression().first()

    override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary {
        val priorJourneys = journeyRepository.getJourneys().filter { existing ->
            existing.id != journey.id && ProgressionEngine.JourneyOrder.compare(existing, journey) < 0
        }
        val territories = territoryRepository.getTerritories()
        val modeStopCatalogs = modeStopCatalogRepository.observeModeStopCatalogs().first()
        return ProgressionEngine.summarizeJourneyRewards(
            priorJourneys = priorJourneys,
            acceptedJourney = journey,
            territories = territories,
            modeStopCatalogs = modeStopCatalogs,
        )
    }
}
