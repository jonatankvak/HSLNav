package com.helstop.core.data.attribution

import com.helstop.core.model.TransitDataFreshness
import kotlinx.coroutines.flow.Flow

interface DataAttributionRepository {
    fun observeTransitDataFreshness(): Flow<TransitDataFreshness>
}
