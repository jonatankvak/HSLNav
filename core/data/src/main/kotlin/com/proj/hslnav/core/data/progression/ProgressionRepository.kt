package com.proj.hslnav.core.data.progression

import com.proj.hslnav.core.data.catalog.ModeCatalogRepository
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.territory.TerritoryRepository
import com.proj.hslnav.core.model.PlayerProgression
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

interface ProgressionRepository {
    fun observeProgression(): Flow<PlayerProgression>

    suspend fun getCurrentProgression(): PlayerProgression
}

@Singleton
class DefaultProgressionRepository @Inject constructor(
    private val journeyRepository: JourneyRepository,
    private val territoryRepository: TerritoryRepository,
    private val modeCatalogRepository: ModeCatalogRepository,
) : ProgressionRepository {
    override fun observeProgression(): Flow<PlayerProgression> =
        combine(
            journeyRepository.observeJourneys(),
            modeCatalogRepository.observeModeCatalogs(),
        ) { journeys, modeCatalogs ->
            ProgressionEngine.derive(
                journeys = journeys,
                territories = territoryRepository.getTerritories(),
                modeCatalogs = modeCatalogs,
            )
        }

    override suspend fun getCurrentProgression(): PlayerProgression =
        observeProgression().first()
}
