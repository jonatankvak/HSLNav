package com.helstop.core.data.progression

import com.helstop.core.common.coroutines.ApplicationScope
import com.helstop.core.common.coroutines.DefaultDispatcher
import com.helstop.core.data.catalog.ModeStopCatalogRepository
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.data.ongoing.journeyOrNull
import com.helstop.core.data.territory.TerritoryRepository
import com.helstop.core.database.journey.JourneyDurableStore
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.PlayerProgression
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Accepted **Journeys** and the **Progression** derived from them.
 *
 * Derives everything on a background thread, so callers do not have to.
 *
 * The observed flows are derived once for all collectors and stay up to date while nobody collects,
 * so a new collector gets the latest value at once. They can fail; collecting again starts over.
 */
interface ProgressionRepository {
    fun observeProgression(): Flow<PlayerProgression>

    /** Every accepted **Journey**, newest first, with everything it earned **XP** for. */
    fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>>

    /**
     * The accepted **Journey** and what it added to the ones before it, or null when it is not saved.
     * Always read again, so it includes a **Journey** that was saved just before.
     */
    suspend fun getJourneyReveal(journeyId: String): JourneyReveal?

    /** Removes every accepted **Journey**, which returns all **Progression** to its starting state. */
    suspend fun resetAllProgress(): Result<Unit>
}

@Singleton
class DefaultProgressionRepository @Inject internal constructor(
    private val journeyStore: JourneyDurableStore,
    private val territoryRepository: TerritoryRepository,
    private val modeStopCatalogRepository: ModeStopCatalogRepository,
    private val ongoingJourneyRepository: OngoingJourneyRepository,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    @ApplicationScope sharingScope: CoroutineScope,
) : ProgressionRepository {
    private val progression: Flow<PlayerProgression> =
        combine(
            journeyStore.observeJourneys(),
            modeStopCatalogRepository.observeModeStopCatalogs(),
        ) { journeys, modeStopCatalogs ->
            ProgressionEngine.derive(
                journeys = journeys,
                territories = territoryRepository.getTerritories(),
                modeStopCatalogs = modeStopCatalogs,
            )
        }.flowOn(dispatcher).shareUntilFailure(sharingScope)

    private val journeyHistory: Flow<List<JourneyHistoryEntry>> =
        journeyStore.observeJourneys().map { journeys ->
            ProgressionEngine.deriveHistory(journeys, territoryRepository.getTerritories())
        }.flowOn(dispatcher).shareUntilFailure(sharingScope)

    override fun observeProgression(): Flow<PlayerProgression> = progression

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> = journeyHistory

    override suspend fun getJourneyReveal(journeyId: String): JourneyReveal? = withContext(dispatcher) {
        ProgressionEngine.deriveReveal(
            journeyId = journeyId,
            journeys = journeyStore.getJourneys(),
            territories = territoryRepository.getTerritories(),
            modeStopCatalogs = modeStopCatalogRepository.observeModeStopCatalogs().first(),
        )
    }

    // Whatever the reason, the player is told that the reset failed and can try again.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun resetAllProgress(): Result<Unit> = try {
        journeyStore.resetAllJourneys()
        val ongoing = ongoingJourneyRepository.state.first { it !is OngoingJourneyState.Loading }.journeyOrNull
        if (ongoing?.phase is OngoingJourneyPhase.Ended.Accepted) {
            ongoingJourneyRepository.dismiss()
        }
        Result.success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }
}
