package com.helstop.app.strip

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.data.ongoing.LocationProblemCause
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.data.ongoing.VehicleChoice
import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.data.ongoing.VehicleRoute
import com.helstop.core.data.ongoing.status
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fixtures.sampleJourneyOnBoard
import com.helstop.core.testing.fixtures.sampleTramRide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val CompactPhone = DpSize(width = 360.dp, height = 640.dp)

@RunWith(AndroidJUnit4::class)
class JourneyStripTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val events = mutableListOf<JourneyStripEvent>()
    private var uiState by mutableStateOf(shown(sampleJourneyOnBoard().status))
    private var isOnExplore by mutableStateOf(true)

    @Test
    fun riding_expandsToTheStopsAndFinish() {
        setStrip()
        composeRule.onNodeWithText("Kaisaniemenkatu").assertIsDisplayed()
        composeRule.onNode(hasText("Tram 3 · ", substring = true)).assertIsDisplayed()
        composeRule.onNodeWithText("Finish journey").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Show more about your journey").assertIsTouchable().performClick()
        uiState = uiState.copy(view = JourneyStripView.EXPANDED)
        composeRule.onNodeWithContentDescription("2 stops passed").assertIsDisplayed()
        composeRule.onNodeWithText("Finish journey").assertIsTouchable().performClick()
        composeRule.onNodeWithContentDescription("Show less about your journey").performClick()

        assertEquals(listOf(JourneyStripEvent.Expand, JourneyStripEvent.Finish, JourneyStripEvent.Collapse), events)
    }

    @Test
    fun finishBetweenStops_hasTwoButtonsOfEqualSize() {
        uiState = uiState.copy(view = JourneyStripView.FINISH_WARNING)
        setStrip()

        composeRule.onNodeWithText("Still on tram 3?").assertIsDisplayed()
        val finish = composeRule.onNodeWithText("Finish anyway").assertIsTouchable()
        val keepRiding = composeRule.onNodeWithText("Keep riding").assertIsTouchable()
        assertSideBySide(finish, keepRiding)
        finish.performClick()
        keepRiding.performClick()
        assertEquals(listOf(JourneyStripEvent.FinishAnyway, JourneyStripEvent.Collapse), events)
    }

    @Test
    fun gotOff_finishIsReadyWithoutExpanding() {
        uiState = shown(OngoingJourneyStatus.GotOff(VehicleRoute(TransitMode.TRAM, "3"), TransitMode.TRAM, 3))
        setStrip()

        composeRule.onNodeWithText("Tram 3 counts · 3 stops").assertIsDisplayed()
        composeRule.onNodeWithText("Finish and see rewards").assertIsTouchable().performClick()
        assertEquals(listOf(JourneyStripEvent.Finish), events)
    }

    @Test
    fun everyLocationProblem_offersFinishAndItsOwnWayOut() {
        setStrip()
        mapOf(
            LocationProblemCause.TURNED_OFF to ("Turn on" to JourneyStripEvent.TurnOnLocation),
            LocationProblemCause.NOT_ALLOWED to ("Allow location" to JourneyStripEvent.AllowPreciseLocation),
            LocationProblemCause.APPROXIMATE_ONLY to
                ("Allow precise location" to JourneyStripEvent.AllowPreciseLocation),
        ).forEach { (cause, wayOut) ->
            val (label, event) = wayOut
            events.clear()
            uiState = shown(OngoingJourneyStatus.LocationProblem(cause))

            composeRule.onNodeWithText("Finish").assertIsTouchable().performClick()
            composeRule.onNodeWithText(label).assertIsTouchable().performClick()
            assertEquals(listOf(JourneyStripEvent.Finish, event), events)
            composeRule.onNodeWithText(label, useUnmergedTree = true).assertShowsAllText()
        }
    }

    @Test
    fun everyWayOut_reachesWhoCanHandleIt() {
        val calls = mutableListOf<String>()
        composeRule.setContent {
            HelStopTheme {
                JourneyStripHost(
                    uiState = uiState,
                    isOnExplore = false,
                    onAction = { calls += it.toString() },
                    onRefreshLocation = {},
                    onAllowPreciseLocation = { calls += "allow" },
                    onTurnOnLocation = { calls += "turn on" },
                    onOpenExplore = { calls += "explore" },
                )
            }
        }

        listOf(
            OngoingJourneyStatus.LocationProblem(LocationProblemCause.TURNED_OFF) to "Turn on",
            OngoingJourneyStatus.LocationProblem(LocationProblemCause.NOT_ALLOWED) to "Allow location",
            OngoingJourneyStatus.LocationProblem(LocationProblemCause.APPROXIMATE_ONLY) to "Allow precise location",
            OngoingJourneyStatus.RewardsReady to "See rewards",
        ).forEach { (status, button) ->
            uiState = shown(status)
            composeRule.onNodeWithText(button).performClick()
        }

        assertEquals(listOf("turn on", "allow", "allow", "explore"), calls)
    }

    @Test
    fun rewardsAndReasons_openExploreFromOtherTabs() {
        isOnExplore = false
        uiState = shown(OngoingJourneyStatus.RewardsReady)
        setStrip()
        composeRule.onNodeWithText("See rewards").performClick()

        uiState = shown(OngoingJourneyStatus.NothingCounted(listOf("No HSL vehicle moved along with you."), true))
        composeRule.onNodeWithText(
            "No HSL vehicle moved along with you. Your path is on the map, and nothing was saved.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("See why").performClick()
        isOnExplore = true
        composeRule.onNodeWithText("Back to map").performClick()

        assertEquals(
            listOf(JourneyStripEvent.OpenExplore, JourneyStripEvent.OpenExplore, JourneyStripEvent.Dismiss),
            events,
        )
    }

    @Test
    fun whileThePlayerCanOnlyWait_thereIsNothingToTap() {
        setStrip()
        listOf(OngoingJourneyStatus.Checking, OngoingJourneyStatus.WaitingForInternet).forEach { status ->
            uiState = shown(status)
            composeRule.onNodeWithText(status.title).assertIsDisplayed()
            listOf("Finish", "Finish journey", "Back to map").forEach { label ->
                composeRule.onNodeWithText(label).assertDoesNotExist()
            }
        }
    }

    @Test
    fun twoShortChoices_sitSideBySide() {
        val question = question(sampleTramRide("10", "A"), sampleTramRide("4", "A", "B"))
        uiState = asking(question)
        setStrip()

        composeRule.onNodeWithText("Which tram are you on?").assertIsDisplayed()
        composeRule.onNodeWithText("Finish").assertDoesNotExist()
        val tram4 = composeRule.onNodeWithText("Tram 4").assertIsTouchable()
        assertSideBySide(tram4, composeRule.onNodeWithText("Tram 10").assertIsTouchable())
        tram4.performClick()
        composeRule.onNodeWithText("Not sure").assertIsTouchable().performClick()
        assertEquals(
            listOf(
                JourneyStripEvent.Answer(question, VehicleChoice.Vehicles(listOf(LiveVehicleId(40, 4)))),
                JourneyStripEvent.Answer(question, VehicleChoice.NotSure),
            ),
            events,
        )
    }

    @Test
    fun longChoices_areStacked() {
        uiState = asking(
            question(sampleTramRide("4", "A", "B"), sampleTramRide("4", "A", "C", vehicleNumber = 41)),
        )
        setStrip()

        assertStacked(
            composeRule.onNode(hasText("Tram 4") and hasText("to B")).assertIsTouchable(),
            composeRule.onNode(hasText("Tram 4") and hasText("to C")).assertIsTouchable(),
        )
    }

    @Test
    fun aPress_isDroppedWhenTheStripAsksAboutAnotherRide() {
        val first = question(sampleTramRide("4", "A", "B"), sampleTramRide("10", "A"))
        val wayBack = question(
            sampleTramRide("4", "B", "A", startedAtEpochMillis = 900_000L),
            sampleTramRide("10", "B", startedAtEpochMillis = 900_000L),
        )
        uiState = asking(first)
        setStrip()

        composeRule.onNodeWithText("Tram 4").performTouchInput { down(center) }
        uiState = asking(wayBack)
        composeRule.onNodeWithText("Tram 4").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(emptyList<JourneyStripEvent>(), events)

        composeRule.onNodeWithText("Tram 4").performClick()
        assertEquals(listOf(wayBack), answers().map { it.question })
    }

    @Test
    fun aPress_isKeptOnlyWhileTheChoiceIsTheSame() {
        val tram4 = sampleTramRide("4", "A", "B")
        val tram7 = sampleTramRide("7", "A", "B")
        val tram10 = sampleTramRide("10", "A")
        val together = question(tram4, tram7, tram10)
        val otherMatchFirst = question(tram7, tram4, tram10)
        val split = question(tram4, tram7.copy(stops = tram7.stops.drop(1)), tram10)
        uiState = asking(together)
        setStrip()
        fun answersOfPress(pressed: String, next: VehicleQuestion, released: String): List<Set<LiveVehicleId>> {
            events.clear()
            uiState = asking(together)
            composeRule.onNodeWithText(pressed).performTouchInput { down(center) }
            uiState = asking(next)
            composeRule.onNodeWithText(released).performTouchInput { up() }
            composeRule.waitForIdle()
            return answers().map { it.choice.vehicleIds.toSet() }
        }

        assertEquals(emptyList<Any>(), answersOfPress("Tram 4 or 7", split, released = "Tram 4"))
        assertEquals(
            listOf(setOf(LiveVehicleId(40, 4), LiveVehicleId(40, 7))),
            answersOfPress("Tram 4 or 7", otherMatchFirst, released = "Tram 4 or 7"),
        )
    }

    @Test
    fun largeText_stacksButtonsAndScrollsWithoutCuttingAnythingOff() {
        uiState = asking(
            question(
                sampleTramRide("4", "Lasipalatsi", "Kauppatori"),
                sampleTramRide("7", "Lasipalatsi", "Kauppatori"),
                sampleTramRide("4", "Kauppatori", vehicleNumber = 41),
                sampleTramRide("10", "Lasipalatsi"),
            ),
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                Strip(CompactPhone.copy(height = 320.dp))
            }
        }

        composeRule.onNodeWithText("from Lasipalatsi to Kauppatori", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertShowsAllText()
        composeRule.onNodeWithText("Not sure").performScrollTo().assertIsTouchable()

        uiState = shown(sampleJourneyOnBoard().status).copy(view = JourneyStripView.FINISH_WARNING)
        assertStacked(
            composeRule.onNodeWithText("Finish anyway").performScrollTo(),
            composeRule.onNodeWithText("Keep riding"),
        )
    }

    private fun setStrip() = composeRule.setContent { Strip(CompactPhone) }

    @Composable
    private fun Strip(size: DpSize) = HelStopTheme {
        Box(modifier = Modifier.size(size)) {
            JourneyStrip(uiState = uiState, isOnExplore = isOnExplore, onEvent = events::add)
        }
    }

    private fun answers() = events.filterIsInstance<JourneyStripEvent.Answer>()

    private fun shown(status: OngoingJourneyStatus) =
        JourneyStripUiState(startedAtEpochMillis = System.currentTimeMillis() - 131_000L, status = status)

    private fun asking(question: VehicleQuestion) =
        shown(OngoingJourneyStatus.Asking(question, isBeforeReveal = false))

    private fun question(vararg rides: Ride) = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList()))

    private fun SemanticsNodeInteraction.assertIsTouchable() =
        assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)

    private fun assertSideBySide(start: SemanticsNodeInteraction, end: SemanticsNodeInteraction) {
        val first = start.getUnclippedBoundsInRoot()
        val second = end.getUnclippedBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(first.right < second.left)
        assertEquals((first.right - first.left).value, (second.right - second.left).value, 1f)
    }

    private fun assertStacked(above: SemanticsNodeInteraction, below: SemanticsNodeInteraction) {
        val first = above.getUnclippedBoundsInRoot()
        val second = below.getUnclippedBoundsInRoot()
        assertEquals(first.left, second.left)
        assertTrue(first.bottom < second.top)
    }

    private fun SemanticsNodeInteraction.assertShowsAllText() {
        val layouts = mutableListOf<TextLayoutResult>()
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(layout.didOverflowHeight)
        assertTrue((0 until layout.lineCount).none(layout::isLineEllipsized))
    }
}
