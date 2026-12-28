package com.proj.hslnav.navigation

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.proj.hslnav.MainActivity
import com.proj.hslnav.MainThreadRule
import com.proj.hslnav.core.data.journey.JourneyRepository
import com.proj.hslnav.core.data.ongoing.OngoingJourneyTracker
import com.proj.hslnav.core.database.ongoing.OngoingJourneyStore
import com.proj.hslnav.core.database.ongoing.StoredOngoingJourneyInfo
import com.proj.hslnav.core.testing.fixtures.sampleLiveTramJourney
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Starts where a live **Journey** has just been accepted, because riding needs a real vehicle. */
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

    // Each test opens the app itself, after saving what the app should find.
    @get:Rule(order = 3)
    val composeRule = createEmptyComposeRule()

    @Inject lateinit var journeyRepository: JourneyRepository

    @Inject lateinit var ongoingJourneyStore: OngoingJourneyStore

    @Inject lateinit var ongoingJourneyTracker: OngoingJourneyTracker

    private val journey = sampleLiveTramJourney()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        deleteJourneys()
    }

    @After
    fun tearDown() {
        scenario?.close()
        deleteJourneys()
    }

    @Test
    fun acceptedLiveJourney_opensItsRevealOnceAndUpdatesExplore() {
        saveJourney()
        saveUnseenResult()
        openApp()

        waitForText("Journey complete!")
        composeRule.onNodeWithText("2 new discoveries").assertIsDisplayed()
        scenario?.recreate()
        waitForText("Journey complete!")

        composeRule.onNodeWithText("Back to map").performClick()
        // The reveal suggests the same challenge as Explore, so wait until it is gone.
        waitForNoText("Journey complete!")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Journey complete!").assertDoesNotExist()
        composeRule.onNodeWithText("Discover 3 transit locations").assertIsDisplayed()
        assertNull(runBlocking { ongoingJourneyStore.load() })
        assertEquals(listOf(journey.id), runBlocking { journeyRepository.getJourneys() }.map { it.id })
    }

    @Test
    fun acceptedJourney_showsInHistoryAndProfileUntilProgressIsReset() {
        saveJourney()
        openApp()
        waitForText("Discover 3 transit locations")

        openTab("Journeys")
        waitForText("1 accepted journey")
        composeRule.onNodeWithText(journey.title).assertIsDisplayed().performClick()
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
        waitForText("No journeys yet. Start one on Explore and it will appear here.")
        openTab("Explore")
        waitForText("Take your first journey")
    }

    private fun openApp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun saveJourney() = runBlocking { journeyRepository.saveAcceptedJourney(journey).getOrThrow() }

    /** As the app leaves it when an **Ongoing Journey** is accepted while nobody is looking. */
    private fun saveUnseenResult() = runBlocking {
        ongoingJourneyStore.create(
            StoredOngoingJourneyInfo(
                id = journey.id,
                startedAtEpochMillis = journey.startedAtEpochMillis,
                finishedAtEpochMillis = journey.finishedAtEpochMillis,
                outcome = """{"acceptedJourneyId":"${journey.id}"}""",
            ),
        )
        // Accepting it in the background leaves it loaded, so Explore starts with an ended journey.
        ongoingJourneyTracker.load()
    }

    private fun deleteJourneys() = runBlocking {
        ongoingJourneyStore.delete(journey.id)
        journeyRepository.resetAllJourneys().getOrThrow()
    }

    private fun openTab(label: String) {
        composeRule.onNode(hasText(label) and isSelectable()).performClick()
    }

    private fun waitForText(text: String) = waitUntilShown(text, isShown = true)

    private fun waitForNoText(text: String) = waitUntilShown(text, isShown = false)

    private fun waitUntilShown(text: String, isShown: Boolean) {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() == isShown
        }
    }
}
