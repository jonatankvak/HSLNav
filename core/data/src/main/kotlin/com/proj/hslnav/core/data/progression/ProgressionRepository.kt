package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.common.coroutines.ApplicationScope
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Derives everything on a background thread, so callers do not have to.
 *
 * The observed flows are derived once for all collectors and stay up to date while nobody collects,
 * so a new collector gets the latest value at once. They can fail; collecting again starts over.
 */
interface ProgressionRepository {
    fun observeProgression(): Flow<PlayerProgression>

    /** Every accepted Journey, newest first, with the XP it earned. */
    fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>>

    /** Always read again, so it includes a Journey that was saved just before. */
    suspend fun getCurrentProgression(): PlayerProgression

    /**
     * Derives the reward delta for [journey] against all accepted journeys strictly preceding it
     * in chronological order ([ProgressionEngine.JourneyOrder]). Idempotent whether called before
     * [JourneyRepository.saveAcceptedJourney] or after saving.
     */
    suspend fun summarizeJourneyRewards(journey: Journey): JourneyRewardSummary
}

@Singleton
class DefaultProgressionRepository @Inject constructor(
    private val journeyRepository: JourneyRepository,
    private val territoryRepository: TerritoryRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    @ApplicationScope sharingScope: CoroutineScope,
) : ProgressionRepository {
    private val progression: Flow<PlayerProgression> =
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

    private val sharedProgression = progression.shareUntilFailure(sharingScope)

    private val sharedJourneyHistory: Flow<List<JourneyHistoryEntry>> =
        journeyRepository.observeJourneys().map { journeys ->
            deriveJourneyHistory(journeys, territoryRepository.getTerritories())
        }.flowOn(dispatcher).shareUntilFailure(sharingScope)

    override fun observeProgression(): Flow<PlayerProgression> = sharedProgression

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> = sharedJourneyHistory

    // The shared value may not include a Journey that was saved a moment ago.
    override suspend fun getCurrentProgression(): PlayerProgression = progression.first()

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
