package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.common.coroutines.DefaultDispatcher
import com.proj.hslnav.core.data.catalog.ModeStopCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyHistoryEntry
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.PlayerProgression
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Derives everything on a background thread, so callers do not have to. */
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
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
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
        }.flowOn(dispatcher)

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> =
        journeyRepository.observeJourneys().map { journeys ->
            deriveJourneyHistory(journeys, territoryRepository.getTerritories())
        }.flowOn(dispatcher)

    override suspend fun getCurrentProgression(): PlayerProgression =
        observeProgression().first()

    override suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary = withContext(dispatcher) {
        val priorJourneys = journeyRepository.getJourneys().filter { existing ->
            existing.id != journey.id && ProgressionEngine.JourneyOrder.compare(existing, journey) < 0
        }
        ProgressionEngine.summarizeJourneyRewards(
            priorJourneys = priorJourneys,
            acceptedJourney = journey,
            territories = territoryRepository.getTerritories(),
            modeStopCatalogs = modeStopCatalogRepository.observeModeStopCatalogs().first(),
        )
    }
}
