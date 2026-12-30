package com.proj.hslnav.navigation

import android.Manifest
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

/** An **Ongoing Journey** can be accepted while the player looks at any tab. */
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
