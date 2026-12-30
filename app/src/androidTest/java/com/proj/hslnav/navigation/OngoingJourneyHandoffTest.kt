package com.proj.hslnav.navigation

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
import com.proj.hslnav.HiltTestActivity
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.OngoingJourneyState
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.testing.fakes.FakeOngoingJourneyRepository
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import com.proj.hslnav.core.testing.fixtures.sampleVehicleQuestion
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

    @Inject lateinit var journeyRepository: JourneyRepository

    private val journey = sampleLiveTramJourney()
    private val ongoingJourneyRepository = FakeOngoingJourneyRepository()

    @Before
    fun setUp() {
        hiltRule.inject()
        runBlocking {
            journeyRepository.resetAllJourneys().getOrThrow()
            journeyRepository.saveAcceptedJourney(journey).getOrThrow()
        }
        val handoff = OngoingJourneyHandoffViewModel(ongoingJourneyRepository)
        composeRule.setContent {
            HslNavTheme { HslNavAppRoot(ongoingJourneyHandoff = handoff) }
        }
    }

    @After
    fun tearDown() {
        runBlocking { journeyRepository.resetAllJourneys().getOrThrow() }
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
        finishedAtEpochMillis = null,
        phase = OngoingJourneyPhase.TRACKING,
        questions = listOf(sampleVehicleQuestion()),
    )

    private fun unverified() = OngoingJourney(
        id = journey.id,
        startedAtEpochMillis = journey.startedAtEpochMillis,
        finishedAtEpochMillis = journey.finishedAtEpochMillis,
        phase = OngoingJourneyPhase.ENDED,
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
        composeRule.onNodeWithTag(HslNavAppTestTags.OngoingJourneyPrompt).assertDoesNotExist()

        openTab(tab)
        waitForText(title)
        composeRule.onNode(hasText(tab) and isSelectable()).assertIsSelected()
        composeRule.onNodeWithTag(HslNavAppTestTags.OngoingJourneyPrompt).assertIsDisplayed()
        composeRule.onNodeWithText(action).assertHeightIsAtLeast(48.dp).performClick()

        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNode(hasText("Explore") and isSelectable()).assertIsSelected()
        composeRule.onNodeWithTag(HslNavAppTestTags.OngoingJourneyPrompt).assertDoesNotExist()
        assertEquals(0, ongoingJourneyRepository.dismissCount)
    }

    private fun checkRevealOpensOnceFrom(tab: String) {
        openTab(tab)
        ongoingJourneyRepository.setState(
            OngoingJourneyState.Active(
                OngoingJourney(
                    id = journey.id,
                    startedAtEpochMillis = journey.startedAtEpochMillis,
                    finishedAtEpochMillis = journey.finishedAtEpochMillis,
                    phase = OngoingJourneyPhase.ENDED,
                    acceptedJourneyId = journey.id,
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
