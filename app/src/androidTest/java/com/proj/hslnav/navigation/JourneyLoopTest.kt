package com.proj.hslnav.navigation

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.proj.hslnav.MainActivity
import com.proj.hslnav.MainThreadRule
import com.proj.hslnav.core.data.journey.JourneyRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class JourneyLoopTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    // Otherwise the location dialog covers the app when it opens.
    @get:Rule(order = 1)
    val locationPermissionRule: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_FINE_LOCATION,
    )

    // Before the activity, so that opening the app is checked too.
    @get:Rule(order = 2)
    val mainThreadRule = MainThreadRule()

    @get:Rule(order = 3)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var journeyRepository: JourneyRepository

    @Before
    fun setUp() {
        hiltRule.inject()
        resetJourneys()
    }

    @After
    fun resetJourneys() {
        runBlocking { journeyRepository.resetAllJourneys().getOrThrow() }
    }

    @Test
    fun exploreToRevealAndBack_savesOneJourneyAndUpdatesExplore() {
        startSimulatedJourney("Kauppatori to Suomenlinna")
        waitForText("Review journey")

        composeRule.onNode(hasText("Kauppatori") and isToggleable()).performClick().assertIsOff()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNode(hasText("Kauppatori") and isToggleable()).assertIsOff()
        composeRule.onNodeWithText("Accept journey").performClick()

        waitForText("Journey complete!")
        composeRule.onNodeWithText("1 new discovery").assertIsDisplayed()
        val journey = runBlocking { journeyRepository.getJourneys() }.single()
        assertEquals(listOf("Suomenlinna, päälait"), journey.visitedStops.map { it.stopName })

        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Discover 3 transit locations")
        assertEquals(1, runBlocking { journeyRepository.getJourneys() }.size)
    }

    @Test
    fun journeyStartedFromTheJourneysTab_endsOnExplore() {
        waitForText("Journeys")
        composeRule.onNodeWithText("Journeys").performClick()
        waitForText("No journeys yet. Your accepted journeys will appear here.")

        startSimulatedJourney("Kauppatori to Suomenlinna")
        waitForText("Review journey")
        composeRule.onNodeWithText("Accept journey").performClick()
        waitForText("Journey complete!")
        composeRule.onNodeWithText("Back to map").performClick()

        waitForText("Discover 3 transit locations")
        composeRule.onNodeWithText("Journey history").assertDoesNotExist()
    }

    @Test
    fun acceptedJourney_showsInHistoryAndProfileUntilProgressIsReset() {
        startSimulatedJourney("Kauppatori to Suomenlinna")
        waitForText("Review journey")
        composeRule.onNodeWithText("Accept journey").performClick()
        waitForText("Journey complete!")
        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Discover 3 transit locations")

        openTab("Journeys")
        waitForText("1 accepted journey")
        composeRule.onNodeWithText("Kauppatori to Suomenlinna").assertIsDisplayed().performClick()
        waitForText("2 stops")
        composeRule.onNodeWithContentDescription("Close").performClick()
        waitForText("1 accepted journey")

        openTab("Profile")
        waitForText("Reset all progress")
        composeRule.onNode(hasText("Journeys") and hasText("1")).assertIsDisplayed()
        composeRule.onNodeWithText("Reset all progress").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete everything").performClick()
        waitForText("0 XP in total")
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()

        openTab("Journeys")
        waitForText("No journeys yet. Your accepted journeys will appear here.")
        openTab("Explore")
        waitForText("Take your first journey")
    }

    @Test
    fun systemBack_leavesPlaybackForThePickerAndThenJourneys() {
        startSimulatedJourney("Kamppi to Kalasatama")

        Espresso.pressBack()
        waitForText("Kamppi to Kalasatama")
        composeRule.onNodeWithText("Finish now").assertDoesNotExist()
        assertTrue(runBlocking { journeyRepository.getJourneys() }.isEmpty())

        Espresso.pressBack()
        waitForText("Journey history")
    }

    @Test
    fun leavingReview_asksBeforeDiscardingTheJourney() {
        startSimulatedJourney("Kamppi to Kalasatama")
        composeRule.onNodeWithText("Finish now").performClick()
        waitForText("Review journey")

        Espresso.pressBack()
        waitForText("Discard this journey?")
        composeRule.onNodeWithText("Keep reviewing").performClick()
        composeRule.onNodeWithText("Discard this journey?").assertDoesNotExist()
        composeRule.onNodeWithText("Review journey").assertIsDisplayed()

        composeRule.onNodeWithText("Discard").performClick()
        composeRule.onNodeWithText("Discard journey").performClick()
        waitForText("Kamppi to Kalasatama")
        composeRule.onNodeWithText("Review journey").assertDoesNotExist()
        assertTrue(runBlocking { journeyRepository.getJourneys() }.isEmpty())
    }

    private fun openTab(label: String) {
        composeRule.onNode(hasText(label) and isSelectable()).performClick()
    }

    private fun startSimulatedJourney(title: String) {
        openTab("Journeys")
        waitForText("Start journey")
        composeRule.onNodeWithText("Start journey").performClick()
        waitForText(title)
        composeRule.onNodeWithText(title).performClick()
        waitForText("Finish now")
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
