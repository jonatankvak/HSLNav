package com.proj.hslnav.navigation

import com.proj.hslnav.feature.journey.navigation.JourneyHistoryDestination
import com.proj.hslnav.feature.profile.navigation.ProfileDestination
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class HslNavNavigationPolicyTest {

    @Test
    fun tabRoutes_roundTripThroughKotlinSerialization() {
        val journeysJson = Json.encodeToString(JourneyHistoryDestination.serializer(), JourneyHistoryDestination)
        val profileJson = Json.encodeToString(ProfileDestination.serializer(), ProfileDestination)

        assertEquals(
            JourneyHistoryDestination,
            Json.decodeFromString(JourneyHistoryDestination.serializer(), journeysJson),
        )
        assertEquals(
            ProfileDestination,
            Json.decodeFromString(ProfileDestination.serializer(), profileJson),
        )
    }
}
