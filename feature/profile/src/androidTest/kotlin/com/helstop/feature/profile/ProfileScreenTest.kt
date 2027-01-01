package com.helstop.feature.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.helstop.core.data.privacy.DataController
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.testing.fixtures.samplePlayerProgression
import com.helstop.core.testing.fixtures.samplePopulatedPlayerProgression
import com.helstop.feature.profile.diagnostics.DiagnosticsSwitchActions
import com.helstop.feature.profile.diagnostics.DiagnosticsUiState
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var uiState: ProfileUiState by mutableStateOf(ProfileUiState.Content(samplePlayerProgression()))
    private var resetFailed by mutableStateOf(false)
    private var isResetting by mutableStateOf(false)
    private var diagnostics: DiagnosticsUiState by mutableStateOf(DiagnosticsUiState.Hidden)
    private var turnedOffCount = 0
    private var resetCount = 0
    private var retryCount = 0
    private var goToExploreCount = 0

    @Test
    fun emptyProfile_showsLevelOneAndNothingToReset() {
        showScreen()

        composeRule.onNode(hasText("Level 1") and hasText("50 XP to level 2")).assertIsDisplayed()
        composeRule.onNode(hasText("Kallio & Sörnäinen") and hasText("12 stops to go")).assertExists()
        composeRule.onNode(hasText("First Ride") and hasText("0 of 1") and hasStateDescription("Locked")).assertExists()
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()

        composeRule.onNodeWithText("Ride somewhere to explore your first one.").assertExists()
        composeRule.onNodeWithText("Go to Explore").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, goToExploreCount)
    }

    @Test
    fun populatedProfile_showsProgressFromTheProgression() {
        val progression = samplePopulatedPlayerProgression()
        uiState = ProfileUiState.Content(progression)
        showScreen()

        composeRule.onNode(hasText("${progression.totalXp}") and hasText("XP")).assertIsDisplayed()
        composeRule.onNode(hasText("2") and hasText("stops")).assertIsDisplayed()
        composeRule.onNode(hasText("1") and hasText("journey")).assertIsDisplayed()
        composeRule.onNode(
            hasText("Metro") and hasText("2 of 2") and hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f)),
        ).assertExists()
        composeRule.onNodeWithText("Bus").assertDoesNotExist()
        composeRule.onNode(hasText("Central Helsinki") and hasText("14 stops to go")).assertExists()
        composeRule.onNode(hasText("First Ride") and hasText("+25 XP") and hasStateDescription("Unlocked"))
            .assertExists()
        composeRule.onNodeWithText("Go to Explore").assertDoesNotExist()
    }

    /** Half an hour from midnight, so that another time zone gives another day. */
    @Test
    fun claimedAndExploredTerritories_showTheLocalDay() {
        val progression = samplePlayerProgression()
        val (claimed, explored) = progression.territoryProgress
        val days = mapOf(
            ProgressionEngine.territoryClaimAchievementId(claimed.territory.id) to december(day = 11, "23:30"),
            ProgressionEngine.territoryExploreAchievementId(explored.territory.id) to december(day = 6, "00:30"),
        )
        uiState = ProfileUiState.Content(
            progression.copy(
                territoryProgress = listOf(
                    claimed.copy(discoveredCount = claimed.claimCount),
                    explored.copy(discoveredCount = explored.targetCount),
                ),
                achievements = progression.achievements.map { it.copy(unlockedAtEpochMillis = days[it.id]) },
            ),
        )
        showScreen()

        composeRule.onNode(hasText(claimed.territory.name) and hasParts("Claimed", "Dec", "11")).assertExists()
        composeRule.onNode(hasText(explored.territory.name) and hasParts("Explored", "Dec", "6")).assertExists()
    }

    private fun december(day: Int, time: String): Long =
        LocalDate.of(2026, Month.DECEMBER, day).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli()

    private fun hasParts(vararg parts: String): SemanticsMatcher =
        parts.map { hasText(it, substring = true) }.reduce(SemanticsMatcher::and)

    /** Their cards say it already. */
    @Test
    fun achievementsAboutATerritory_areNotListedAgain() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        showScreen()

        composeRule.onNodeWithText("Network Explorer").assertExists()
        composeRule.onNodeWithText("Explore Central Helsinki").assertDoesNotExist()
        composeRule.onNodeWithText("Claim Central Helsinki").assertDoesNotExist()
    }

    @Test
    fun reset_needsConfirmationAndReturnsToTheEmptyProfile() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        showScreen()

        composeRule.onNodeWithText("Reset all progress").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("You will lose 1 journey, 2 stops, and", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Keep my progress").performClick()
        composeRule.onNodeWithText("Reset all progress?").assertDoesNotExist()
        assertEquals(0, resetCount)

        composeRule.onNodeWithText("Reset all progress").performClick()
        composeRule.onNodeWithText("Delete everything").performClick()
        assertEquals(1, resetCount)
        composeRule.onNodeWithText("50 XP to level 2").assertExists()
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()
    }

    @Test
    fun failedReset_showsAMessageAndKeepsProgress() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        resetFailed = true
        showScreen()

        composeRule.onNode(hasText("Reset all progress") and hasText("Nothing was deleted. Please try again."))
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithText("Reset all progress?").assertIsDisplayed()
    }

    @Test
    fun resettingInProgress_disablesResetButton() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        isResetting = true
        showScreen()

        composeRule.onNodeWithText("Resetting…")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun failedProfile_showsRetryAction() {
        uiState = ProfileUiState.Error
        showScreen()

        composeRule.onNodeWithText("Your progress didn't load")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Try again")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retryCount)
    }

    @Test
    fun loading_isShownOnlyWhenItTakesLong() {
        composeRule.mainClock.autoAdvance = false
        uiState = ProfileUiState.Loading
        showScreen()

        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your progress").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithContentDescription("Loading your progress").assertIsDisplayed()
    }

    /** Reports can always be turned off, whatever happens to the progress. */
    @Test
    fun appRowsAreThereWithoutProgress_butNotReset() {
        diagnostics = reportsOn()
        for (state in listOf(ProfileUiState.Loading, ProfileUiState.Error)) {
            uiState = state
            if (state == ProfileUiState.Loading) showScreen()
            composeRule.onNode(isToggleable()).performScrollTo().assertIsOn()
            composeRule.onNodeWithText("Map and data credits").assertExists()
            composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()
        }
        composeRule.onNode(isToggleable()).performClick()
        assertEquals(1, turnedOffCount)
    }

    @Test
    fun aBuildThatCannotSendReports_hasNoRowsAboutThem() {
        showScreen()
        composeRule.onNode(isToggleable()).assertDoesNotExist()
        composeRule.onNodeWithText("What the reports contain").assertDoesNotExist()
        composeRule.onNodeWithText("Map and data credits").assertExists()
    }

    @Test
    fun withTheLargestText_everythingCanBeReadAndUsed() {
        uiState = ProfileUiState.Content(samplePopulatedPlayerProgression())
        diagnostics = reportsOn()
        showScreen(fontScale = 2f)

        val central = composeRule.onNodeWithText("Central Helsinki").performScrollTo().getUnclippedBoundsInRoot()
        val kallio = composeRule.onNodeWithText("Kallio & Sörnäinen").getUnclippedBoundsInRoot()
        assertEquals("One column of cards", central.left, kallio.left)
        composeRule.onNode(hasText("First Ride") and hasText("+25 XP")).performScrollTo().assertIsDisplayed()

        composeRule.onNode(isToggleable()).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reset all progress").performScrollTo().performClick()
        composeRule.onNodeWithText("Keep my progress").assertIsDisplayed()
        composeRule.onNodeWithText("Delete everything").assertIsDisplayed().performClick()
        assertEquals(1, resetCount)
    }

    private fun reportsOn() = DiagnosticsUiState.Shown(
        controller = DataController("Test Controller", "privacy@example.com"),
        isOn = true,
        needsAnswer = false,
    )

    private fun showScreen(fontScale: Float = 1f) = composeRule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            HelStopTheme {
                ProfileScreen(
                    uiState = uiState,
                    onRetry = { retryCount++ },
                    onGoToExplore = { goToExploreCount++ },
                ) {
                    AppSection(
                        progression = (uiState as? ProfileUiState.Content)?.progression,
                        dataFreshness = null,
                        diagnostics = diagnostics,
                        diagnosticsActions = DiagnosticsSwitchActions(
                            onAsk = {},
                            onTurnOff = { turnedOffCount++ },
                            onRetryAnswer = {},
                        ),
                        isResetting = isResetting,
                        resetFailed = resetFailed,
                        onOpenReportDetails = {},
                        onOpenDataCredits = {},
                        onResetProgress = {
                            resetCount++
                            uiState = ProfileUiState.Content(samplePlayerProgression())
                        },
                    )
                }
            }
        }
    }
}
