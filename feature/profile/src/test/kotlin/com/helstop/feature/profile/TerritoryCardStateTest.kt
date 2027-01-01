package com.helstop.feature.profile

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.model.PlayerProgression
import com.helstop.core.model.TerritoryProgress
import com.helstop.core.testing.fixtures.samplePlayerProgression
import com.helstop.core.testing.fixtures.samplePopulatedPlayerProgression
import com.helstop.core.testing.fixtures.sampleTerritory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerritoryCardStateTest {
    @Test
    fun theOrderIsClaimedExploredAndThenTheClosest() {
        val cards = territoryCards(
            progressionOf(
                "far" to 0,
                "started, two to go" to 1,
                "explored" to 3,
                "claimed" to 5,
                "also explored" to 4,
                "started, one to go" to 2,
            ),
        )

        assertEquals(
            listOf("claimed", "explored", "also explored", "started, one to go", "started, two to go", "far"),
            cards.map(TerritoryCardState::name),
        )
    }

    /** A Territory where the player has been is not ahead of a closer one where they have not. */
    @Test
    fun aCloserTerritoryComesFirst_evenWithoutStops() {
        val started = progress("started", discovered = 1, target = 3)
        val small = progress("small", discovered = 0, target = 1)
        val cards = territoryCards(samplePlayerProgression().copy(territoryProgress = listOf(started, small)))

        assertEquals(listOf("small", "started"), cards.map(TerritoryCardState::name))
        assertEquals(listOf(TerritoryStage.NotStarted, TerritoryStage.Started), cards.map(TerritoryCardState::stage))
    }

    @Test
    fun theStatusSaysTheDayOrTheStopsToGo() {
        val progression = progressionOf("none" to 0, "one left" to 2, "explored" to 3, "claimed" to 5)
        val explored = ProgressionEngine.territoryExploreAchievementId("explored")
        val claimed = ProgressionEngine.territoryClaimAchievementId("claimed")
        val dated = progression.copy(
            achievements = progression.achievements.map {
                when (it.id) {
                    explored -> it.copy(unlockedAtEpochMillis = 6)
                    claimed -> it.copy(unlockedAtEpochMillis = 11)
                    else -> it
                }
            },
        )

        assertEquals(
            listOf("Claimed 11 Dec", "Explored 6 Dec", "1 stop to go", "3 stops to go"),
            territoryCards(dated).map { card -> card.status { "$it Dec" } },
        )
    }

    @Test
    fun theStatusHasNoDay_whenItIsUnknown() {
        val cards = territoryCards(progressionOf("explored" to 3, "claimed" to 5))

        assertEquals(listOf("Claimed", "Explored"), cards.map { card -> card.status { error("There is no day") } })
    }

    @Test
    fun aTerritoryIsClaimed_whenItsMilestoneIsAlsoItsClaim() {
        val small = progress("small", discovered = 5, target = 5)
        val cards = territoryCards(samplePlayerProgression().copy(territoryProgress = listOf(small)))

        assertEquals(listOf(TerritoryStage.Claimed), cards.map(TerritoryCardState::stage))
    }

    @Test
    fun achievementsAboutATerritoryAreLeftToTheCards() {
        val achievements = achievementsOutsideTerritories(samplePopulatedPlayerProgression())
        assertEquals(
            listOf("First Ride", "Getting Around", "Across Helsinki", "Network Explorer"),
            achievements.map { it.title },
        )
        assertTrue(achievements.first().isUnlocked)
    }

    private fun progressionOf(vararg discoveredByName: Pair<String, Int>): PlayerProgression {
        val territories = discoveredByName.map { (name, _) -> progress(name, discovered = 0, target = 3).territory }
        return samplePlayerProgression(territories = territories).copy(
            territoryProgress = discoveredByName.map { (name, count) -> progress(name, count, target = 3) },
        )
    }

    private fun progress(name: String, discovered: Int, target: Int) = TerritoryProgress(
        territory = sampleTerritory(id = name, name = name, targetDiscoveryCount = target, claimDiscoveryCount = 5),
        discoveredLocationIds = emptySet(),
        discoveredCount = discovered,
        targetCount = target,
        claimCount = 5,
    )
}
