package com.helstop.app.navigation

import android.Manifest
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.helstop.app.HiltTestActivity
import com.helstop.app.strip.JourneyStripViewModel
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.database.journey.JourneyDurableStore
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.testing.fakes.FakeLocationRepository
import com.helstop.core.testing.fakes.FakeOngoingJourneyRepository
import com.helstop.core.testing.fixtures.sampleLiveTramJourney
import com.helstop.core.testing.fixtures.sampleVehicleQuestion
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** An **Ongoing Journey** can be accepted, ask a question, or end with nothing verified while any tab is open. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OngoingJourneyHandoffTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val locationPermissionRule: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )

    @get:Rule(order = 2)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Inject lateinit var journeyStore: JourneyDurableStore

    private val journey = sampleLiveTramJourney()
    private val ongoingJourneyRepository = FakeOngoingJourneyRepository()

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            journeyStore.resetAllJourneys()
            journeyStore.saveAcceptedJourney(journey)
        }
        val handoff = OngoingJourneyHandoffViewModel(ongoingJourneyRepository)
        val strip = JourneyStripViewModel(ongoingJourneyRepository, FakeLocationRepository())
        composeRule.setContent {
            HelStopTheme { HelStopAppRoot(ongoingJourneyHandoff = handoff, journeyStrip = strip) }
        }
    }

    @After
    fun tearDown() {
        runBlocking { journeyStore.resetAllJourneys() }
    }

    @Test
    fun acceptedJourney_opensItsRevealOnceOnExplore() {
        showJourney(OngoingJourneyPhase.Ended.Accepted(journey.finishedAtEpochMillis, journey.id))

        waitForText("Journey complete!")
        assertEquals(1, ongoingJourneyRepository.dismissCount)
        leaveReveal()
        composeRule.onNodeWithText("Journey complete!").assertDoesNotExist()
    }

    @Test
    fun acceptedJourney_waitsOnOtherTabsUntilThePlayerWantsToSeeIt() {
        listOf("Journeys", "Profile").forEach { tab ->
            openTab(tab)
            showJourney(OngoingJourneyPhase.Ended.Accepted(journey.finishedAtEpochMillis, journey.id + tab))
            waitForText("Your rewards are ready")
            composeRule.onNode(hasText(tab) and isSelectable()).assertIsSelected()

            composeRule.onNodeWithText("See rewards").performClick()
            composeRule.waitUntil(timeoutMillis = 30_000) {
                composeRule.onAllNodesWithTag(HelStopAppTestTags.BottomBar).fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithTag(HelStopAppTestTags.JourneyStrip).assertDoesNotExist()
            composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
            waitForText("Start journey")
        }
    }

    @Test
    fun openQuestion_isAnsweredOnEveryTabWithoutLeavingIt() {
        listOf("Explore", "Journeys", "Profile").forEachIndexed { index, tab ->
            openTab(tab)
            showJourney(OngoingJourneyPhase.Tracking(questions = listOf(sampleVehicleQuestion())))
            waitForText("Which tram are you on?")

            composeRule.onNodeWithText("Tram 4").performClick()

            waitForText("Looking for your ride")
            assertEquals(index + 1, ongoingJourneyRepository.recordedAnswers.size)
            composeRule.onNode(hasText(tab) and isSelectable()).assertIsSelected()
        }
    }

    @Test
    fun journeyThatDidNotCount_isExplainedOnExplore() {
        openTab("Profile")
        showJourney(OngoingJourneyPhase.Ended.NothingVerified(journey.finishedAtEpochMillis))
        waitForText("This one didn't count")

        composeRule.onNodeWithText("See why").performClick()
        waitForText("Back to map")
        composeRule.onNode(hasText("Explore") and isSelectable()).assertIsSelected()
        assertEquals(0, ongoingJourneyRepository.dismissCount)

        composeRule.onNodeWithText("Back to map").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(HelStopAppTestTags.JourneyStrip).assertDoesNotExist()
    }

    /** Explore itself reads the real repository here, so only the strip shows this journey. */
    private fun showJourney(phase: OngoingJourneyPhase) {
        ongoingJourneyRepository.setState(
            OngoingJourneyState.Active(
                OngoingJourney(
                    id = journey.id,
                    startedAtEpochMillis = journey.startedAtEpochMillis,
                    phase = phase,
                ),
            ),
        )
    }

    private fun leaveReveal() {
        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Start journey")
    }

    private fun openTab(label: String) {
        composeRule.onNode(hasText(label) and isSelectable()).performClick()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
