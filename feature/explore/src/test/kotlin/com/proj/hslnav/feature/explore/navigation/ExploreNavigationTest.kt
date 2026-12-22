package com.proj.hslnav.feature.explore.navigation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ExploreNavigationTest {

    @Test
    fun exploreDestination_roundTripsThroughKotlinSerialization() {
        val encoded = Json.encodeToString(ExploreDestination.serializer(), ExploreDestination)
        val decoded = Json.decodeFromString(ExploreDestination.serializer(), encoded)

        assertEquals(ExploreDestination, decoded)
    }
}
