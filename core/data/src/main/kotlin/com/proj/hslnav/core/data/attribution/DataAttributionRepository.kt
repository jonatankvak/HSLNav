package com.proj.hslnav.core.data.attribution

import com.proj.hslnav.core.model.TransitDataFreshness
import kotlinx.coroutines.flow.Flow

interface DataAttributionRepository {
    fun observeTransitDataFreshness(): Flow<TransitDataFreshness>
}
