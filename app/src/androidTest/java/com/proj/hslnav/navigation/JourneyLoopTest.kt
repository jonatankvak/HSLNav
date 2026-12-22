package com.proj.hslnav.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.MainActivity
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

    @get:Rule(order = 1)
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
        openReviewWithTwoStops()

        composeRule.onNode(hasText("Kamppi") and isToggleable()).performClick().assertIsOff()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNode(hasText("Kamppi") and isToggleable()).assertIsOff()
        composeRule.onNodeWithText("Accept journey").performClick()

        waitForText("Journey complete!")
        composeRule.onNodeWithText("1 new discovery").assertIsDisplayed()
        val journey = runBlocking { journeyRepository.getJourneys() }.single()
        assertEquals(listOf("Rautatientori"), journey.visitedStops.map { it.stopName })

        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Start journey")
        waitForText("Discover 3 transit locations")
        assertEquals(1, runBlocking { journeyRepository.getJourneys() }.size)
    }

    @Test
    fun discardingInReview_savesNothingAndReturnsToThePicker() {
        openReviewWithTwoStops()
        composeRule.onNodeWithText("Discard").performClick()

        waitForText("Kamppi to Kalasatama")
        assertTrue(runBlocking { journeyRepository.getJourneys() }.isEmpty())
    }

    private fun openReviewWithTwoStops() {
        waitForText("Start journey")
        composeRule.onNodeWithText("Start journey").performClick()
        waitForText("Kamppi to Kalasatama")
        composeRule.onNodeWithText("Kamppi to Kalasatama").performClick()
        waitForText("2 stops detected")
        composeRule.onNodeWithText("Finish now").performClick()
        waitForText("Review journey")
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
