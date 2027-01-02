package com.helstop.app.navigation

import android.Manifest
import android.content.Intent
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
import com.helstop.app.MainActivity
import com.helstop.app.MainThreadRule
import com.helstop.core.data.ongoing.OngoingJourneyRepository
import com.helstop.core.data.ongoing.OngoingJourneyState
import com.helstop.core.database.journey.JourneyDurableStore
import com.helstop.core.database.ongoing.OngoingJourneyStore
import com.helstop.core.location.FakeLocationOverride
import com.helstop.core.location.LocationState
import com.helstop.core.model.HelsinkiCenter
import com.helstop.core.model.OngoingJourneyOutcome
import com.helstop.core.testing.fixtures.sampleLiveTramJourney
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Inject lateinit var journeyStore: JourneyDurableStore

    @Inject lateinit var ongoingJourneyStore: OngoingJourneyStore

    @Inject lateinit var ongoingJourneyRepository: OngoingJourneyRepository

    @Inject lateinit var fakeLocation: FakeLocationOverride

    private val journey = sampleLiveTramJourney()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        hiltRule.inject()
        // Pin inside Helsinki so an emulator outside the HSL area does not hide the Now row's goal.
        fakeLocation.set(HelsinkiFix)
        deleteJourneys()
    }

    @After
    fun tearDown() {
        scenario?.close()
        fakeLocation.clear()
        deleteJourneys()
    }

    @Test
    fun acceptedLiveJourney_showsRewardsOnExploreUntilDoneAndSurvivesTabSwitchAndRecreate() {
        saveJourney()
        saveUnseenResult()
        openApp()

        // sampleLiveTramJourney is the first journey (2 new stops + First Ride + Take your first journey = 65 XP -> Level 2!).
        waitForText("Level 2!")
        composeRule.onNodeWithText("Done").assertIsDisplayed()

        // Leaving Explore without Done keeps the rewards ready on other tabs and brings them back on Explore.
        openTab("Journeys")
        waitForText("Your rewards are ready")
        composeRule.onNodeWithText("See rewards").performClick()
        waitForText("Level 2!")

        // Recreating the activity without tapping Done also brings the rewards back on Explore.
        scenario?.recreate()
        waitForText("Level 2!")

        composeRule.onNodeWithText("Done").performClick()
        waitForText("Start journey")
        waitForText("Discover 3 stops")
        composeRule.onNodeWithText("Level 2!").assertDoesNotExist()
        assertNull(runBlocking { ongoingJourneyStore.load() })
        assertEquals(listOf(journey.id), runBlocking { journeyStore.getJourneys() }.map { it.id })
    }

    @Test
    fun tappingTheResultNotification_showsOnExploreWhyNothingWasSaved() {
        saveUnseenResult(outcome = OngoingJourneyOutcome(acceptedJourneyId = null, rejected = emptyList()))
        openApp()
        waitForText("This one didn't count")
        openTab("Journeys")
        waitForText("Your first journey goes here")

        // As the notification does. Copy the launch intent without ActivityScenario's CLEAR_TASK
        // flags so Android delivers onNewIntent to this MainActivity instead of replacing it with
        // an untracked instance that scenario?.close() cannot tear down.
        var activityBefore: MainActivity? = null
        scenario?.onActivity { activity ->
            activityBefore = activity
            activity.startActivity(
                Intent(activity.intent)
                    .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(MainActivity.EXTRA_OPEN_ONGOING_RESULT, true),
            )
        }

        waitForText("This one didn't count")
        scenario?.onActivity { activity -> assertSame(activityBefore, activity) }
        composeRule.onNodeWithText("Back to map").performClick()
        waitForText("Start journey")
        composeRule.onNodeWithText("This one didn't count").assertDoesNotExist()
    }

    @Test
    fun acceptedJourney_showsInHistoryAndProfileUntilProgressIsReset() {
        saveJourney()
        openApp()
        waitForText("Discover 3 stops")

        openTab("Journeys")
        waitForText(journey.title)
        composeRule.onNodeWithText(journey.title).assertIsDisplayed().performClick()
        waitForText("2 new stops")
        composeRule.onNodeWithContentDescription("Close").performClick()
        // Only the list counts all stops.
        waitForText("2 stops", substring = true)

        openTab("Profile")
        waitForText("Reset all progress")
        composeRule.onNode(hasText("journey") and hasText("1")).assertIsDisplayed()
        composeRule.onNodeWithText("Reset all progress").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete everything").performClick()
        waitForText("50 XP to level 2")
        composeRule.onNodeWithText("Reset all progress").assertDoesNotExist()

        openTab("Journeys")
        waitForText("Your first journey goes here")
        composeRule.onNodeWithText("Go to Explore").performClick()
        waitForText("Take your first journey")
    }

    private fun openApp() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun saveJourney() = runBlocking { journeyStore.saveAcceptedJourney(journey) }

    /** As the app leaves it when an **Ongoing Journey** ends while nobody is looking. */
    private fun saveUnseenResult(
        outcome: OngoingJourneyOutcome = OngoingJourneyOutcome(
            acceptedJourneyId = journey.id,
            rejected = emptyList(),
        ),
    ) = runBlocking {
        ongoingJourneyStore.create(journey.id, journey.startedAtEpochMillis)
        ongoingJourneyStore.update(
            journeyId = journey.id,
            finishedAtEpochMillis = journey.finishedAtEpochMillis,
            outcome = outcome,
        )
        // Ending it in the background leaves it loaded, so the app starts with an ended journey.
        ongoingJourneyRepository.state.first { it !is OngoingJourneyState.Loading }
    }

    private fun deleteJourneys() = runBlocking {
        ongoingJourneyStore.delete(journey.id)
        journeyStore.resetAllJourneys()
    }

    private fun openTab(label: String) {
        composeRule.onNode(hasText(label) and isSelectable()).performClick()
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val HELSINKI_FIX_ACCURACY_METERS = 10f
        const val HELSINKI_FIX_TIMESTAMP_MILLIS = 1_000L

        val HelsinkiFix = LocationState.Fix(
            position = HelsinkiCenter,
            accuracyMeters = HELSINKI_FIX_ACCURACY_METERS,
            timestampMillis = HELSINKI_FIX_TIMESTAMP_MILLIS,
        )
    }
}
