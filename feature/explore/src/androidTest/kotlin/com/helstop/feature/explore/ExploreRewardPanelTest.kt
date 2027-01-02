package com.helstop.feature.explore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.LocalReducedMotionEnabled
import com.helstop.core.maps.JourneyMapData
import com.helstop.core.maps.JourneyTrail
import com.helstop.core.model.PlayerLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val CompactPhone = DpSize(width = 360.dp, height = 740.dp)
private val ShortCompactPhone = DpSize(width = 360.dp, height = 640.dp)

@RunWith(AndroidJUnit4::class)
class ExploreRewardPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun normalJourney_hidesFilterChipsAndRecenterAndDoneDismissesFromStart() {
        val events = mutableListOf<ExploreEvent>()
        var coveredBottom = 0.dp
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HelStopTheme {
                Box(Modifier.size(CompactPhone)) {
                    ExploreScreen(
                        uiState = ExploreUiState(rewards = sampleReadyRewards(rows = emptyList(), totalXp = 20)),
                        onEvent = events::add,
                        mapContent = { _, coveredEdges -> coveredBottom = coveredEdges.calculateBottomPadding() },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag(ExploreTestTags.ModeFilterRow).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).assertDoesNotExist()
        composeRule.onNodeWithText("2 new stops").assertIsDisplayed()
        composeRule.onNodeWithText("Tram 3 · 3 stops in all").assertIsDisplayed()
        assertTrue("Reward panel covers the bottom of the map", coveredBottom > 100.dp)

        // Done works immediately during Beat 1 without skipping first.
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf(ExploreEvent.DismissRewards), events)
    }

    @Test
    fun tapToSkip_snapsImmediatelyToFullXpAndRows() {
        composeRule.mainClock.autoAdvance = false
        val rewards = sampleReadyRewards(
            title = "Level 4!",
            subtitle = "3 new stops · tram 3",
            baseXp = 30,
            totalXp = 95,
            leveledUp = true,
            rows = listOf(
                ExploreRewardRow(
                    id = "t-kallio",
                    kind = ExploreRewardRowKind.TERRITORY_EXPLORED,
                    title = "Kallio & Sörnäinen",
                    subtitle = "Territory explored",
                    xp = 25,
                ),
                ExploreRewardRow(
                    id = "c-8",
                    kind = ExploreRewardRowKind.CHALLENGE,
                    title = "Discover 8 stops",
                    subtitle = "Challenge done",
                    xp = 40,
                ),
            ),
        )
        composeRule.setContent {
            HelStopTheme {
                Box(Modifier.size(CompactPhone)) {
                    ExploreScreen(
                        uiState = ExploreUiState(rewards = rewards),
                        onEvent = {},
                        mapContent = { _, _ -> },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.mainClock.advanceTimeByFrame()

        // Before Beat 4, header XP has not rolled up to +95 yet and rows are hidden.
        composeRule.onNodeWithText("+95").assertDoesNotExist()
        composeRule.onNodeWithText("Discover 8 stops").assertDoesNotExist()

        // Tap anywhere on the panel (not a button) to skip immediately.
        composeRule.onNodeWithText("Level 4!").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+95").assertIsDisplayed()
        composeRule.onNodeWithText("Kallio & Sörnäinen").assertIsDisplayed()
        composeRule.onNodeWithText("Discover 8 stops").assertIsDisplayed()
    }

    @Test
    fun reducedMotion_showsCompletedSummaryOnFirstFrameWithoutTap() {
        composeRule.mainClock.autoAdvance = false
        val rewards = sampleReadyRewards(
            title = "Level 3!",
            subtitle = "3 new stops · tram 3",
            baseXp = 30,
            totalXp = 160,
            leveledUp = true,
            rows = listOf(
                ExploreRewardRow(
                    "t",
                    ExploreRewardRowKind.TERRITORY_EXPLORED,
                    "Central Helsinki",
                    "Territory explored",
                    25,
                ),
                ExploreRewardRow("a", ExploreRewardRowKind.ACHIEVEMENT, "First Ride", "Achievement", 25),
                ExploreRewardRow(
                    "c",
                    ExploreRewardRowKind.CHALLENGE,
                    "3 challenges done",
                    "Your first journey, 3 stops, and a territory",
                    80,
                ),
            ),
        )
        composeRule.setContent {
            HelStopTheme {
                CompositionLocalProvider(LocalReducedMotionEnabled provides true) {
                    Box(Modifier.size(CompactPhone)) {
                        ExploreScreen(
                            uiState = ExploreUiState(rewards = rewards),
                            onEvent = {},
                            mapContent = { _, _ -> },
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("+160").assertIsDisplayed()
        // Central Helsinki appears in both the top HUD Territory Pill and the Territory reward row.
        composeRule.onAllNodesWithText("Central Helsinki").assertCountEquals(2)
        composeRule.onNodeWithText("Territory explored").assertIsDisplayed()
        composeRule.onNodeWithText("First Ride").assertIsDisplayed()
        composeRule.onNodeWithText("3 challenges done").assertIsDisplayed()
    }

    @Test
    fun loadingState_waits300msBeforeShowingAndDoneWorks() {
        val events = mutableListOf<ExploreEvent>()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HelStopTheme {
                Box(Modifier.size(CompactPhone)) {
                    ExploreScreen(
                        uiState = ExploreUiState(rewards = ExploreRewardsUiState.Loading("j1", path = null)),
                        onEvent = events::add,
                        mapContent = { _, _ -> },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Adding up your journey…").assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithText("Adding up your journey…").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).performClick()
        assertEquals(listOf(ExploreEvent.DismissRewards), events)
    }

    @Test
    fun errorState_offersTryAgainAndDone() {
        val events = mutableListOf<ExploreEvent>()
        composeRule.setContent {
            HelStopTheme {
                Box(Modifier.size(CompactPhone)) {
                    ExploreScreen(
                        uiState = ExploreUiState(rewards = ExploreRewardsUiState.Error("j1", path = null)),
                        onEvent = events::add,
                        mapContent = { _, _ -> },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Your journey is saved").assertIsDisplayed()
        composeRule.onNodeWithText("We couldn't show what you earned. The stops and XP are already yours.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RewardRetryButton).assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(ExploreEvent.RetryRewards, ExploreEvent.DismissRewards), events)
    }

    @Test
    fun longRewardList_capsAt60PercentAndScrollsBetweenHeaderAndDone() {
        val rows = (1..8).map { index ->
            ExploreRewardRow(
                id = "row-$index",
                kind = if (index <= 2) ExploreRewardRowKind.TERRITORY_EXPLORED else ExploreRewardRowKind.DROPPED_RIDE,
                title = "Reward item $index",
                subtitle = if (index <= 2) "Territory explored" else "You finished while the bus was between stops.",
                xp = if (index <= 2) 25 else null,
            )
        }
        composeRule.setContent {
            HelStopTheme {
                CompositionLocalProvider(LocalReducedMotionEnabled provides true) {
                    Box(Modifier.size(CompactPhone)) {
                        ExploreScreen(
                            uiState = ExploreUiState(rewards = sampleReadyRewards(rows = rows, totalXp = 70)),
                            onEvent = {},
                            mapContent = { _, _ -> },
                        )
                    }
                }
            }
        }

        val panelBounds = composeRule.onNodeWithTag(ExploreTestTags.RewardPanel).getUnclippedBoundsInRoot()
        assertTrue(
            "Panel height (${panelBounds.height}) must be at most 60% of ${CompactPhone.height}",
            panelBounds.height <= CompactPhone.height * 0.60f + 1.dp,
        )
        composeRule.onNodeWithText("2 new stops").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertIsDisplayed()
        composeRule.onNodeWithText("Reward item 8").performScrollTo().assertIsDisplayed()
        // Header and Done remain pinned after scrolling.
        composeRule.onNodeWithText("2 new stops").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertIsDisplayed()
    }

    @Test
    fun largeTextReady_movesXpBelowTitleAndPlacesRowXpBelowText() {
        val rewards = sampleReadyRewards(
            title = "Level 4!",
            subtitle = "3 new stops · tram 3",
            baseXp = 30,
            totalXp = 95,
            leveledUp = true,
            rows = listOf(
                ExploreRewardRow(
                    "t",
                    ExploreRewardRowKind.TERRITORY_EXPLORED,
                    "Kallio & Sörnäinen",
                    "Territory explored",
                    25,
                ),
                ExploreRewardRow("c", ExploreRewardRowKind.CHALLENGE, "Discover 8 stops", "Challenge done", 40),
            ),
        )
        composeRule.setContent {
            HelStopTheme {
                CompositionLocalProvider(
                    LocalReducedMotionEnabled provides true,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.6f),
                ) {
                    Box(Modifier.size(CompactPhone)) {
                        ExploreScreen(
                            uiState = ExploreUiState(rewards = rewards),
                            onEvent = {},
                            mapContent = { _, _ -> },
                        )
                    }
                }
            }
        }

        val titleBounds = composeRule.onNodeWithText("Level 4!").getUnclippedBoundsInRoot()
        val xpBounds = composeRule.onNodeWithTag(ExploreTestTags.RewardHeaderXp).getUnclippedBoundsInRoot()
        assertTrue("Under large text, XP sits below the title", xpBounds.top >= titleBounds.bottom - 1.dp)
        composeRule.onNodeWithText("+95 XP").assertIsDisplayed()

        val rowTitleBounds = composeRule.onNodeWithText("Kallio & Sörnäinen", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val rowSubtitleBounds = composeRule.onNodeWithText("Territory explored", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val rowXpBounds = composeRule.onNodeWithText("+25 XP", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Under large text, row badge disappears so row text starts aligned with header",
            rowTitleBounds.left <= titleBounds.left + 4.dp,
        )
        assertTrue(
            "Under large text, row XP pill moves below row text",
            rowXpBounds.top >= rowSubtitleBounds.bottom - 1.dp,
        )
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertIsDisplayed()
    }

    @Test
    fun largeTextError_stacksRetryAboveDone() {
        composeRule.setContent {
            HelStopTheme {
                CompositionLocalProvider(
                    LocalReducedMotionEnabled provides true,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.6f),
                ) {
                    Box(Modifier.size(CompactPhone)) {
                        ExploreScreen(
                            uiState = ExploreUiState(rewards = ExploreRewardsUiState.Error("j1", path = null)),
                            onEvent = {},
                            mapContent = { _, _ -> },
                        )
                    }
                }
            }
        }

        val retryNode = composeRule.onNodeWithTag(ExploreTestTags.RewardRetryButton).assertHeightIsAtLeast(48.dp)
        val doneNode = composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertHeightIsAtLeast(48.dp)
        val retryBounds = retryNode.getUnclippedBoundsInRoot()
        val doneBounds = doneNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Under large text, Try again stacks above Done",
            doneBounds.top >= retryBounds.bottom - 1.dp,
        )
    }

    @Test
    fun shortCompactPhone_capsAt60PercentAndPreservesScrollWhenChoreographyFinishes() {
        val rows = (1..8).map { index ->
            ExploreRewardRow(
                id = "row-$index",
                kind = if (index <= 2) ExploreRewardRowKind.TERRITORY_EXPLORED else ExploreRewardRowKind.DROPPED_RIDE,
                title = "Reward item $index",
                subtitle = if (index <= 2) "Territory explored" else "You finished while the bus was between stops.",
                xp = if (index <= 2) 25 else null,
            )
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HelStopTheme {
                Box(Modifier.size(ShortCompactPhone)) {
                    ExploreScreen(
                        uiState = ExploreUiState(rewards = sampleReadyRewards(rows = rows, totalXp = 70)),
                        onEvent = {},
                        mapContent = { _, _ -> },
                    )
                }
            }
        }
        // Advance into Beat 5 before natural completion at 2200ms.
        composeRule.mainClock.advanceTimeBy(1_850L)
        composeRule.mainClock.advanceTimeByFrame()

        val panelBounds = composeRule.onNodeWithTag(ExploreTestTags.RewardPanel).getUnclippedBoundsInRoot()
        assertTrue(
            "Panel height (${panelBounds.height}) must be at most 60% of ${ShortCompactPhone.height}",
            panelBounds.height <= ShortCompactPhone.height * 0.60f + 1.dp,
        )
        // Scroll mid-Beat 5 (while autoAdvance = false, use swipeUp instead of suspending performScrollTo).
        composeRule.onNodeWithTag(ExploreTestTags.RewardRowsList).performTouchInput {
            swipeUp(durationMillis = 100L)
        }
        composeRule.mainClock.advanceTimeBy(50L)
        composeRule.mainClock.advanceTimeByFrame()
        val item1TopBeforeFinish = composeRule.onNodeWithText("Reward item 1").getUnclippedBoundsInRoot().top
        val listTop = composeRule.onNodeWithTag(ExploreTestTags.RewardRowsList).getUnclippedBoundsInRoot().top
        assertTrue("List must be scrolled past Reward item 1 before Beat 5 ends", item1TopBeforeFinish < listTop)

        // Let Beat 5 settle to isFinished = true; scroll position must NOT reset back to top.
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.mainClock.advanceTimeByFrame()
        val item1TopAfterFinish = composeRule.onNodeWithText("Reward item 1").getUnclippedBoundsInRoot().top
        assertTrue(
            "Scroll offset must survive Beat 5 settling to isFinished = true",
            item1TopAfterFinish < listTop,
        )
        composeRule.onNodeWithText("2 new stops").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RewardDoneButton).assertIsDisplayed()
    }

    private fun sampleReadyRewards(
        title: String = "2 new stops",
        subtitle: String = "Tram 3 · 3 stops in all",
        baseXp: Int = 20,
        totalXp: Int = 20,
        leveledUp: Boolean = false,
        rows: List<ExploreRewardRow> = emptyList(),
    ): ExploreRewardsUiState.Ready = ExploreRewardsUiState.Ready(
        journeyId = "journey-1",
        title = title,
        subtitle = subtitle,
        baseXp = baseXp,
        totalXp = totalXp,
        rows = rows,
        previousLevel = PlayerLevel(level = 3, totalXp = 160, currentLevelMinXp = 125, nextLevelMinXp = 225),
        newLevel = PlayerLevel(
            level = if (leveledUp) 4 else 3,
            totalXp = 160 + totalXp,
            currentLevelMinXp = if (leveledUp) 225 else 125,
            nextLevelMinXp = if (leveledUp) 350 else 225,
        ),
        leveledUp = leveledUp,
        hasCelebration = leveledUp,
        featuredTerritory = ExploreRewardTerritory(
            id = "central",
            name = "Central Helsinki",
            previousDiscoveredCount = 3,
            newDiscoveredCount = 5,
            milestoneCount = 3,
            claimCount = 8,
        ),
        preJourneyTerritories = emptyList(),
        highlightedTerritories = emptyList(),
        mapData = JourneyMapData(
            trail = JourneyTrail("journey-1", emptyList()),
            sections = emptyList(),
            locations = emptyList(),
        ),
        newStopCount = 2,
    )
}
