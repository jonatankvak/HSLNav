package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.attribution.DataAttributionRepository
import com.proj.hslnav.core.model.TransitDataFreshness
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakeDataAttributionRepository(
    initialFreshness: TransitDataFreshness = TransitDataFreshness(),
) : DataAttributionRepository {
    private val freshnessFlow = MutableStateFlow(initialFreshness)

    fun setFreshness(freshness: TransitDataFreshness) {
        freshnessFlow.value = freshness
    }

    override fun observeTransitDataFreshness(): Flow<TransitDataFreshness> = freshnessFlow.asStateFlow()
}
