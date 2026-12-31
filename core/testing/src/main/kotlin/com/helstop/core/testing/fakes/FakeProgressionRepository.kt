package com.helstop.core.testing.fakes

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.data.progression.ProgressionRepository
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyReveal
import com.helstop.core.model.ModeStopCatalog
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.Territory
import com.helstop.core.testing.fixtures.sampleHelsinkiTerritories
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Derives everything from one list of **Journeys**, like the real one. An explicit [PlayerProgression]
 * replaces only the derived **Progression**, until the **Journeys** change.
 */
class FakeProgressionRepository(
    initialJourneys: List<Journey> = emptyList(),
    initialProgression: PlayerProgression? = null,
    private val territories: List<Territory> = sampleHelsinkiTerritories(),
    private val modeStopCatalogs: List<ModeStopCatalog> = emptyList(),
) : ProgressionRepository {
    private val saved = MutableStateFlow(Saved(initialJourneys, initialProgression))

    @Volatile
    var resetFailure: Throwable? = null

    fun setJourneys(journeys: List<Journey>) {
        saved.value = Saved(journeys)
    }

    fun setProgression(progression: PlayerProgression) {
        saved.update { it.copy(explicitProgression = progression) }
    }

    override fun observeProgression(): Flow<PlayerProgression> = saved.map {
        it.explicitProgression ?: ProgressionEngine.derive(it.journeys, territories, modeStopCatalogs)
    }.distinctUntilChanged()

    override fun observeJourneyHistory(): Flow<List<JourneyHistoryEntry>> =
        saved.map { ProgressionEngine.deriveHistory(it.journeys, territories) }.distinctUntilChanged()

    override suspend fun getJourneyReveal(journeyId: String): JourneyReveal? =
        ProgressionEngine.deriveReveal(journeyId, saved.value.journeys, territories, modeStopCatalogs)

    override suspend fun resetAllProgress(): Result<Unit> {
        resetFailure?.let { return Result.failure(it) }
        setJourneys(emptyList())
        return Result.success(Unit)
    }

    private data class Saved(
        val journeys: List<Journey>,
        val explicitProgression: PlayerProgression? = null,
    )
}
