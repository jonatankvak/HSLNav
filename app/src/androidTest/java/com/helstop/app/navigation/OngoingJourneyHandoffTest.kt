package com.helstop.app.navigation

import android.Manifest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.helstop.app.HiltTestActivity
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.database.journey.JourneyDurableStore
import com.helstop.core.designsystem.HelStopTheme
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
        composeRule.setContent {
            HelStopTheme { HelStopAppRoot(ongoingJourneyHandoff = handoff) }
        }
    }

    @After
    fun tearDown() {
        runBlocking { journeyStore.resetAllJourneys() }
    }

    @Test
    fun acceptedJourney_opensItsRevealFromExplore() = checkRevealOpensOnceFrom("Explore")

    @Test
    fun acceptedJourney_opensItsRevealFromJourneys() = checkRevealOpensOnceFrom("Journeys")

    @Test
    fun acceptedJourney_opensItsRevealFromProfile() = checkRevealOpensOnceFrom("Profile")

    @Test
    fun openQuestion_isPromptedOnJourneysAndAnsweredOnExplore() =
        checkPromptLeadsToExploreFrom(
            "Journeys",
            trackingWithQuestion(),
            title = "Tram 4 or tram 10?",
            action = "Answer",
        )

    @Test
    fun openQuestion_isPromptedOnProfileAndAnsweredOnExplore() =
        checkPromptLeadsToExploreFrom(
            "Profile",
            trackingWithQuestion(),
            title = "Tram 4 or tram 10?",
            action = "Answer",
        )

    @Test
    fun unverifiedJourney_isPromptedOnJourneysAndExplainedOnExplore() =
        checkPromptLeadsToExploreFrom("Journeys", unverified(), title = "No rides verified", action = "See why")

    @Test
    fun unverifiedJourney_isPromptedOnProfileAndExplainedOnExplore() =
        checkPromptLeadsToExploreFrom("Profile", unverified(), title = "No rides verified", action = "See why")

    private fun trackingWithQuestion() = OngoingJourney(
        id = journey.id,
        startedAtEpochMillis = journey.startedAtEpochMillis,
        phase = OngoingJourneyPhase.Tracking(questions = listOf(sampleVehicleQuestion())),
    )

    private fun unverified() = OngoingJourney(
        id = journey.id,
        startedAtEpochMillis = journey.startedAtEpochMillis,
        phase = OngoingJourneyPhase.Ended.NothingVerified(journey.finishedAtEpochMillis),
    )

    /** Explore reads the real repository here. Its own banner is covered by the tests of `:feature:explore`. */
    private fun checkPromptLeadsToExploreFrom(
        tab: String,
        ongoingJourney: OngoingJourney,
        title: String,
        action: String,
    ) {
        ongoingJourneyRepository.setState(OngoingJourneyState.Active(ongoingJourney))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(HelStopAppTestTags.OngoingJourneyPrompt).assertDoesNotExist()

        openTab(tab)
        waitForText(title)
        composeRule.onNode(hasText(tab) and isSelectable()).assertIsSelected()
        composeRule.onNodeWithTag(HelStopAppTestTags.OngoingJourneyPrompt).assertIsDisplayed()
        composeRule.onNodeWithText(action).assertHeightIsAtLeast(48.dp).performClick()

        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNode(hasText("Explore") and isSelectable()).assertIsSelected()
        composeRule.onNodeWithTag(HelStopAppTestTags.OngoingJourneyPrompt).assertDoesNotExist()
        assertEquals(0, ongoingJourneyRepository.dismissCount)
    }

    private fun checkRevealOpensOnceFrom(tab: String) {
        openTab(tab)
        ongoingJourneyRepository.setState(
            OngoingJourneyState.Active(
                OngoingJourney(
                    id = journey.id,
                    startedAtEpochMillis = journey.startedAtEpochMillis,
                    phase = OngoingJourneyPhase.Ended.Accepted(journey.finishedAtEpochMillis, journey.id),
                ),
            ),
        )
        waitForText("Journey complete!")
        assertEquals(1, ongoingJourneyRepository.dismissCount)

        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Start journey")
        openTab(tab)
        composeRule.onNodeWithText("Journey complete!").assertDoesNotExist()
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
