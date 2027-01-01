package com.helstop.feature.journey

import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.Journey
import com.helstop.core.model.JourneyHistoryEntry
import com.helstop.core.model.JourneyRewards
import com.helstop.core.model.JourneySource
import com.helstop.core.model.JourneyVisitedStop
import com.helstop.core.model.Territory
import com.helstop.core.model.TerritoryPolygon
import com.helstop.core.model.TerritoryReward
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyRewardLineTest {
    private val kallio = territory("kallio", "Kallio & Sörnäinen", west = 24.0)
    private val pasila = territory("pasila", "Pasila", west = 25.0)
    private val center = territory("center", "Central Helsinki", west = 26.0)

    /** Together they unlock every kind of reward, and some journeys give only one kind or none. */
    private val history: List<JourneyHistoryEntry> = ProgressionEngine.deriveHistory(
        journeys = listOf(
            journey(1, stops(kallio, 1..3)),
            journey(2, stops(kallio, 1..1)),
            journey(3, stops(kallio, 4..4)),
            journey(4, stops(kallio, 5..8) + stops(pasila, 1..3)),
            journey(5, stops(center, 1..8)),
            journey(6, stops(center, 9..30)),
            journey(7, emptyList()),
        ),
        territories = listOf(kallio, pasila, center),
    ).asReversed()

    @Test
    fun theLinesInTheDetailsAlwaysAddUpToTheXpInTheHeader() {
        history.forEach { entry ->
            val detail = entry.toDetail()

            assertEquals(entry.journey.id, detail.xpEarned, entry.rewards.toLines().sumOf { it.xp })
            if (detail.rewards.isNotEmpty()) {
                assertEquals(entry.journey.id, detail.xpEarned, detail.rewards.sumOf { it.xp })
            }
        }
        assertTrue("some journeys have lines", history.any { it.toDetail().rewards.isNotEmpty() })
    }

    @Test
    fun theFirstJourneyListsStopsThenTerritoriesThenAchievementsThenChallenges() {
        assertEquals(
            listOf(
                JourneyRewardLine("3 new stops", 30),
                JourneyRewardLine("Kallio & Sörnäinen explored", 25),
                JourneyRewardLine("First Ride", 25),
                JourneyRewardLine("3 challenges done", 80),
            ),
            history.first().toDetail().rewards,
        )
    }

    @Test
    fun aTerritoryExploredAndClaimedAtOnceIsOneLine() {
        val lines = history[4].toDetail().rewards

        assertEquals(JourneyRewardLine("Central Helsinki claimed", 125), lines[1])
        assertTrue(lines.none { it.text == "Central Helsinki explored" })
    }

    @Test
    fun linesAreLeftOutWhenNewStopsAreTheOnlyReward() {
        assertTrue(history[2].toDetail().rewards.isEmpty())
    }

    @Test
    fun aJourneyThatFoundNothingStillSaysWhatItsXpWasFor() {
        assertEquals(listOf(JourneyRewardLine("No new stops", 5)), history[1].toDetail().rewards)
    }

    @Test
    fun theListNamesTheNewStopsAndTheBiggestOtherReward() {
        assertEquals("3 new stops · Kallio & Sörnäinen explored", history[0].toHistoryItem().foundText)
        assertNull(history[1].toHistoryItem().foundText)
        assertEquals("1 new stop", history[2].toHistoryItem().foundText)
        assertEquals("7 new stops · Kallio & Sörnäinen claimed", history[3].toHistoryItem().foundText)
    }

    @Test
    fun aRewardWithoutNewStopsIsStillFound() {
        val rewards = JourneyRewards(
            newLocationIds = emptySet(),
            discoveryXp = 0,
            repeatJourneyXp = 5,
            territories = listOf(TerritoryReward("pasila", "Pasila", isClaimed = false, xp = 25)),
            achievements = emptyList(),
            challenges = emptyList(),
        )

        assertEquals("Pasila explored", rewards.foundText())
        assertEquals(
            listOf(JourneyRewardLine("No new stops", 5), JourneyRewardLine("Pasila explored", 25)),
            rewards.toLines(),
        )
    }

    @Test
    fun theListCountsAStationOnceHoweverOftenItWasVisited() {
        val stop = stops(kallio, 1..2)
        val entry = ProgressionEngine.deriveHistory(listOf(journey(1, stop + stop)), listOf(kallio)).single()

        assertEquals(2, entry.toHistoryItem().stopCount)
    }

    private fun journey(number: Int, stops: List<JourneyVisitedStop>) = Journey(
        id = "journey-$number",
        title = "Journey $number",
        source = JourneySource.LIVE_GPS,
        startedAtEpochMillis = number * 1_000L,
        finishedAtEpochMillis = number * 1_000L + 1,
        visitedStops = stops,
        path = emptyList(),
    )

    private fun stops(territory: Territory, numbers: IntRange) = numbers.map { number ->
        val corner = territory.polygons.single().exteriorRing.first()
        JourneyVisitedStop(
            stopId = "HSL:${territory.id}-$number",
            stopName = "Stop $number",
            stopPosition = GeoPoint(corner.latitude + 0.5, corner.longitude + 0.5),
            stopKind = TransitLocationKind.STOP,
            modes = setOf(TransitMode.TRAM),
            visitedAtEpochMillis = 0L,
        )
    }

    /** One degree wide, so territories at different degrees never touch. */
    private fun territory(id: String, name: String, west: Double) = Territory(
        id = id,
        name = name,
        description = name,
        targetDiscoveryCount = 3,
        claimDiscoveryCount = 8,
        polygons = listOf(
            TerritoryPolygon(
                listOf(
                    GeoPoint(60.0, west),
                    GeoPoint(60.0, west + 1),
                    GeoPoint(61.0, west + 1),
                    GeoPoint(61.0, west),
                ),
            ),
        ),
    )
}
