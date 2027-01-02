package com.helstop.feature.explore

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.data.ongoing.OngoingJourney
import com.helstop.core.data.ongoing.OngoingJourneyPhase
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.location.LocationState
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.NearbyTransitItem
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fixtures.HelsinkiTestCoordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var shownState by mutableStateOf(ExploreUiState())
    private val events = mutableListOf<ExploreEvent>()

    @Test
    fun newPlayerState_rendersLevelOneZeroXpFirstChallengeAndAccessibleControls() {
        setExploreScreen(
            ExploreUiState(
                nearbyTransitState = NearbyTransitUiState.Content(),
                stops = ExploreStops(listOf(sampleStop())),
                userPosition = HelsinkiTestCoordinates.Kallio,
                locationState = fixAt(HelsinkiTestCoordinates.Kallio),
                currentTerritory = ExploreCurrentTerritory(discoveredCount = 0, milestoneCount = 3, claimCount = 8),
                progression = NewPlayerProgression.copy(
                    trackedNetworkDiscoveredCount = 0,
                    trackedNetworkTotalCount = 106,
                ),
            ),
        )

        composeRule.onNodeWithTag(ExploreTestTags.TerritoryPill).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.LevelPill).assertIsDisplayed()
        composeRule.onNodeWithText("LV 1 · 0 XP", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("0 / 8").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.StopsLine).assertIsDisplayed()
        composeRule.onNodeWithText("Suggested challenge", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Take your first journey").assertIsDisplayed()

        // Verify >= 48dp accessible touch targets on key controls
        composeRule.onNodeWithTag(ExploreTestTags.MainButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(ExploreEvent.StartJourney, events.last())

        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals(ExploreEvent.RecenterMap, events.last())

        val tramChip = composeRule.onNodeWithTag(ExploreTestTags.modeChip(TransitMode.TRAM))
        tramChip.assertIsDisplayed()
        val touchHeightDp = with(composeRule.density) {
            tramChip.fetchSemanticsNode().touchBoundsInRoot.height.toDp()
        }
        assertTrue("Expected >= 48dp touch height, got $touchHeightDp", touchHeightDp >= 48.dp)
        tramChip.performClick()
        assertEquals(ExploreEvent.SelectModeFilter(TransitMode.TRAM), events.last())
    }

    @Test
    fun selectedStop_takesThePlaceOfTheGoalUntilItIsClosed() {
        val stop = sampleStop()
        setExploreScreen(stateWithStops(listOf(stop)).copy(selectedStopId = stop.location.id))

        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.SelectedStopRow).assertIsDisplayed()
        composeRule.onNodeWithText("Metro · Tram · 120 m").assertIsDisplayed()
        composeRule.onNodeWithText("+10 XP").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Close stop details").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(ExploreEvent.SelectStop(null)), events)

        shownState = shownState.copy(selectedStopId = null)
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
    }

    @Test
    fun selectedDiscoveredStop_saysSinceWhen() {
        val stop = sampleStop()
        setExploreScreen(
            stateWithStops(listOf(stop)).copy(
                stops = ExploreStops(listOf(stop), discoveryTimes = mapOf(stop.location.id to 1_000L)),
                selectedStopId = stop.location.id,
            ),
        )

        composeRule.onNodeWithText("Metro · Tram · 120 m · since", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Discovered").assertIsDisplayed()
        composeRule.onNodeWithText("+10 XP").assertDoesNotExist()
    }

    @Test
    fun nothingToSuggest_removesTheNowRowAndLeavesRoomForTheMap() {
        setExploreScreen(stateWithStops(listOf(sampleStop())))
        val withGoal = panelHeight()

        shownState = shownState.copy(progression = NewPlayerProgression.copy(activeSuggestedChallenge = null))

        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()
        assertTrue(panelHeight() < withGoal)
    }

    @Test
    fun stopsLine_opensTheListAndCloseBringsBackTheGoal() {
        setExploreScreen(stateWithStops(numberedStops()))
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()

        openList()

        composeRule.onNodeWithText("Nearby stops").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsNotDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.modeChip(TransitMode.TRAM)).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()

        composeRule.onNodeWithTag(ExploreTestTags.CloseListButton).assertHeightIsAtLeast(48.dp).performClick()

        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
    }

    @Test
    fun swipes_openAndCloseThePanelButNeverHideIt() {
        setExploreScreen(stateWithStops(numberedStops()))
        val panel = composeRule.onNodeWithTag(ExploreTestTags.Panel)

        panel.performTouchInput { swipeUp(endY = top - 600f) }
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertIsDisplayed()

        // The list is at its top, so a drag on it moves the panel.
        composeRule.onNodeWithTag(ExploreTestTags.StopList).performTouchInput { swipeDown() }
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()

        panel.performTouchInput { swipeDown() }
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()
        assertPanelReachesBottom()
    }

    @Test
    fun listRow_selectsTheStopAndClosesTheList() {
        val stops = numberedStops()
        setExploreScreen(stateWithStops(stops))
        openList()

        nearbyRow(stops[1]).assert(hasClickAction()).performClick()

        assertEquals(listOf(ExploreEvent.SelectStop(stops[1].location.id)), events)
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
    }

    @Test
    fun loading_isExplainedInTheStopsLine() {
        setExploreScreen(ExploreUiState(nearbyTransitState = NearbyTransitUiState.Loading))

        assertInsideScreen(ExploreTestTags.LoadingStatus)
        composeRule.onNodeWithText("Loading stops…").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()
    }

    @Test
    fun loadFailureOnALowScreen_isExplainedWithTryAgain() {
        setExploreScreen(
            ExploreUiState(
                locationState = LocationState.PermissionRequired,
                nearbyTransitState = NearbyTransitUiState.Error(isInternetProblem = true),
            ),
            modifier = Modifier.height(600.dp),
        )

        assertInsideScreen(ExploreTestTags.StopsProblem)
        composeRule.onNodeWithText("Can't load stops").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RetryButton).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(ExploreEvent.Retry), events)
    }

    @Test
    fun savedStops_offerARefreshThatDoesNotOpenTheList() {
        setExploreScreen(
            stateWithStops(numberedStops()).copy(
                nearbyTransitState = NearbyTransitUiState.Content(StopsFreshness.OFFLINE),
            ),
        )

        composeRule.onNodeWithText("Offline").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.RetryButton).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(ExploreEvent.Retry), events)
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
    }

    @Test
    fun openList_closesWhenTheFilterLeavesNoStops() {
        setExploreScreen(stateWithStops(numberedStops()))
        openList()

        shownState = ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(),
            selectedModeFilter = TransitMode.FERRY,
        )

        assertInsideScreen(ExploreTestTags.StopsProblem)
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()
        assertPanelReachesBottom()
        composeRule.onNodeWithTag(ExploreTestTags.ClearFilterButton).performClick()
        assertEquals(listOf(ExploreEvent.SelectModeFilter(null)), events)
    }

    @Test
    fun largestText_keepsEveryPartOnTheScreenAndTurnsBadgesIntoText() {
        val stop = sampleStop()
        setExploreScreen(stateWithStops(listOf(stop)), modifier = Modifier.width(360.dp), fontScale = 2f)

        composeRule.onNodeWithText("0 of 1 · +20 XP").assertExists()
        composeRule.onNodeWithText("1 new").assertIsDisplayed()
        assertInsideScreen(ExploreTestTags.MainButton)
        assertInsideScreen(ExploreTestTags.StopsLine)

        shownState = shownState.copy(selectedStopId = stop.location.id)
        composeRule.onNodeWithText("Metro · Tram · 120 m · +10 XP").assertExists()

        shownState = shownState.copy(selectedStopId = null, startNotice = ExploreNotice.PHONE_FULL)
        composeRule.onNodeWithText(ExploreNotice.PHONE_FULL.text).assertExists()
        assertInsideScreen(ExploreTestTags.MainButton)

        shownState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Empty)
        assertInsideScreen(ExploreTestTags.RetryButton)
    }

    @Test
    fun nowRowThatIsTooHigh_scrollsAndStillLetsTheListOpen() {
        setExploreScreen(
            stateWithStops(numberedStops()),
            modifier = Modifier.size(width = 360.dp, height = 280.dp),
            fontScale = 2f,
        )
        val lastLine = composeRule.onNodeWithText("0 of 1 · +20 XP", useUnmergedTree = true)
        fun buttonTop() =
            composeRule.onNodeWithTag(ExploreTestTags.MainButton).getUnclippedBoundsInRoot().top
        assertTrue("The Now row has to be too high", lastLine.getUnclippedBoundsInRoot().bottom > buttonTop())

        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).performTouchInput { swipeUp(endY = top - 600f) }

        assertTrue(lastLine.getUnclippedBoundsInRoot().bottom <= buttonTop())
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
        openList()
    }

    @Test
    fun noticeAfterAScrolledGoal_startsAtItsTop() {
        setExploreScreen(
            stateWithStops(numberedStops()),
            modifier = Modifier.size(width = 360.dp, height = 280.dp),
            fontScale = 2f,
        )
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).performTouchInput { swipeUp(endY = top - 600f) }
        assertTrue("The goal has to be scrolled", scrollOf(ExploreTestTags.GoalRow).value() > 0f)

        shownState = shownState.copy(startNotice = ExploreNotice.PRECISE_LOCATION_NEEDED)

        composeRule.onNodeWithContentDescription("Dismiss notice").assertIsDisplayed()
        val noticeScroll = scrollOf(ExploreTestTags.NoticeRow)
        assertTrue("The notice has to be too high", noticeScroll.maxValue() > 0f)
        assertEquals(0f, noticeScroll.value())
    }

    @Test
    fun newProgress_keepsThePlaceInAScrolledGoal() {
        val challenge = checkNotNull(NewPlayerProgression.activeSuggestedChallenge)
        setExploreScreen(
            stateWithStops(numberedStops()),
            modifier = Modifier.size(width = 360.dp, height = 280.dp),
            fontScale = 2f,
        )
        val goal = composeRule.onNodeWithTag(ExploreTestTags.GoalRow)
        goal.performTouchInput { swipeUp(endY = top - 600f) }
        assertTrue("The goal has to be scrolled", scrollOf(ExploreTestTags.GoalRow).value() > 0f)
        val top = goal.getUnclippedBoundsInRoot().top

        shownState = shownState.copy(
            progression = NewPlayerProgression.copy(activeSuggestedChallenge = challenge.copy(currentCount = 1)),
        )

        composeRule.onNodeWithText("1 of 1 · +20 XP", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(top, goal.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun scrollWithoutAFling_neverLeavesThePanelHalfOpen() {
        setExploreScreen(stateWithStops(numberedStops()))
        openList()
        val openHeight = panelHeight()

        // What TalkBack does. The list is at its top, so all of it moves the panel.
        composeRule.onNodeWithTag(ExploreTestTags.StopList).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, -300f)
        }

        composeRule.waitForIdle()
        assertEquals(openHeight.value, panelHeight().value, 1f)
    }

    @Test
    fun back_closesTheListFirst() {
        lateinit var dispatcher: OnBackPressedDispatcher
        shownState = stateWithStops(numberedStops())
        composeRule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            TestScreen()
        }
        openList()

        composeRule.runOnUiThread { dispatcher.onBackPressed() }

        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
    }

    @Test
    fun restoredScreen_keepsTheListOpenOnlyWhileThereAreStops() {
        val restorationTester = StateRestorationTester(composeRule)
        shownState = stateWithStops(numberedStops())
        restorationTester.setContent { TestScreen() }
        openList()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertIsDisplayed()

        shownState = ExploreUiState(nearbyTransitState = NearbyTransitUiState.Loading)
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag(ExploreTestTags.LoadingStatus).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertIsDisplayed()
    }

    @Test
    fun smallAndLandscapeScreens_keepEveryPartOnTheScreen() {
        val stop = sampleStop()
        var size by mutableStateOf(DpSize(360.dp, 640.dp))
        shownState = stateWithStops(listOf(stop))
        composeRule.setContent { TestScreen(modifier = Modifier.size(size)) }

        listOf(DpSize(360.dp, 640.dp), DpSize(400.dp, 340.dp)).forEach { screen ->
            val rows = mapOf(
                ExploreTestTags.GoalRow to stateWithStops(listOf(stop)),
                ExploreTestTags.SelectedStopRow to stateWithStops(listOf(stop)).copy(selectedStopId = stop.location.id),
                ExploreTestTags.NoticeRow to
                    stateWithStops(listOf(stop)).copy(startNotice = ExploreNotice.PHONE_FULL),
            )
            rows.forEach { (row, state) ->
                size = screen
                shownState = state
                assertInsideScreen(row)
                assertInsideScreen(ExploreTestTags.MainButton)
                assertInsideScreen(ExploreTestTags.StopsLine)
            }
        }
    }

    @Test
    fun nearerStopsLoadedAtTopOfList_areShownFirst() {
        val stops = numberedStops()
        setExploreScreen(stateWithStops(stops.drop(5)))
        openList()
        nearbyRow(stops[5]).assertIsDisplayed()

        shownState = stateWithStops(stops)

        nearbyRow(stops[0]).assertIsDisplayed()
    }

    @Test
    fun nearerStopsLoadedWhileScrolled_keepThePlayersPlace() {
        val stops = numberedStops()
        setExploreScreen(stateWithStops(stops.drop(5)))
        openList()
        composeRule.onNodeWithTag(ExploreTestTags.StopList).performScrollToIndex(4)
        nearbyRow(stops[9]).assertIsDisplayed()

        shownState = stateWithStops(stops)

        nearbyRow(stops[9]).assertIsDisplayed()
        nearbyRow(stops[0]).assertDoesNotExist()
    }

    @Test
    fun cityPreview_listsCentralStopsWithoutDistances() {
        val stop = sampleStop()
        setExploreScreen(stateWithStops(listOf(stop)).copy(userPosition = null))

        composeRule.onNodeWithText("1 stop in central Helsinki").assertIsDisplayed()
        openList()
        composeRule.onNodeWithText("Stops in central Helsinki").assertIsDisplayed()
        composeRule.onNodeWithText("Metro · Tram").assertIsDisplayed()
    }

    @Test
    fun levelPill_opensTheProfile() {
        setExploreScreen(ExploreUiState())

        composeRule.onNodeWithTag(ExploreTestTags.LevelPill).assertIsDisplayed().performClick()
        assertEquals(listOf(ExploreEvent.OpenProfile), events)
    }

    @Test
    fun notices_sayWhatIsWrongAndTheBigButtonIsTheWayOut() {
        setExploreScreen(ExploreUiState())
        val outside = LocationState.Fix(HelsinkiTestCoordinates.OutsideHslServiceArea, 5f, 1_000L)
        val states = mapOf(
            ExploreNotice.LOCATION_NOT_ALLOWED to ExploreUiState(locationState = LocationState.PermissionRequired),
            ExploreNotice.LOCATION_OFF to ExploreUiState(locationState = LocationState.ProviderDisabled),
            ExploreNotice.OUTSIDE_HSL_AREA to ExploreUiState(locationState = outside),
        ) + ExploreNotice.entries.filter { it.answersStart }.associateWith { ExploreUiState(startNotice = it) }
        assertEquals(ExploreNotice.entries.toSet(), states.keys)

        states.forEach { (notice, state) ->
            events.clear()
            shownState = state
            composeRule.onNodeWithText(notice.title).assertIsDisplayed()
            composeRule.onNodeWithText(notice.text).assertIsDisplayed()
            composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertDoesNotExist()
            composeRule.onNodeWithTag(ExploreTestTags.MainButton)
                .assertTextEquals(notice.actionLabel)
                .performClick()
            assertEquals(listOf(notice.action), events)

            val close = composeRule.onNodeWithContentDescription("Dismiss notice")
            if (notice.answersStart) close.performClick() else close.assertDoesNotExist()
            assertEquals(notice.answersStart, events.last() == ExploreEvent.DismissStartNotice)
        }
    }

    @Test
    fun noticeCloseButton_isNotCutOffByTheRow() {
        setExploreScreen(ExploreUiState(startNotice = ExploreNotice.PHONE_FULL))

        val target = composeRule.onNodeWithContentDescription("Dismiss notice")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag(ExploreTestTags.Root).performTouchInput {
            val inset = 2.dp
            // The corners are round.
            val center = Offset((target.left + target.right).toPx() / 2, (target.top + target.bottom).toPx() / 2)
            click(center.copy(y = (target.top + inset).toPx()))
            click(center.copy(x = (target.right - inset).toPx()))
        }

        assertEquals(List(2) { ExploreEvent.DismissStartNotice }, events)
    }

    @Test
    fun selectedStop_coversTheNoticeButNotTheWayOut() {
        val stop = sampleStop()
        setExploreScreen(
            stateWithStops(listOf(stop)).copy(
                userPosition = null,
                locationState = LocationState.ProviderDisabled,
                selectedStopId = stop.location.id,
            ),
        )

        composeRule.onNodeWithTag(ExploreTestTags.SelectedStopRow).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.NoticeRow).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.MainButton).assertTextEquals("Turn on location")
    }

    @Test
    fun startThatFailsWhileTheListIsOpen_showsTheNoticeEachTime() {
        setExploreScreen(stateWithStops(numberedStops()))

        repeat(2) {
            openList()
            composeRule.onNodeWithTag(ExploreTestTags.MainButton).performClick()
            shownState = shownState.copy(startNotice = ExploreNotice.START_FAILED)

            composeRule.onNodeWithTag(ExploreTestTags.NoticeRow).assertIsDisplayed()
        }
        assertEquals(List(2) { ExploreEvent.StartJourney }, events)
    }

    @Test
    fun journeyThatStartsWhileTheListIsOpen_leavesThePanelClosed() {
        val explore = stateWithStops(numberedStops())
        setExploreScreen(explore)
        openList()

        // Not by a tap on the button, which closes the list itself.
        val journey = OngoingJourney("live-1", startedAtEpochMillis = 1_000L, OngoingJourneyPhase.Tracking())
        shownState = explore.copy(ongoingJourney = journey)
        composeRule.onNodeWithTag(ExploreTestTags.Panel).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).assertIsDisplayed()

        shownState = explore
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
    }

    @Test
    fun startDuringAFling_keepsTheListClosed() {
        setExploreScreen(stateWithStops(numberedStops()))
        openList()
        val list = composeRule.onNodeWithTag(ExploreTestTags.StopList).getUnclippedBoundsInRoot()
        val button = composeRule.onNodeWithTag(ExploreTestTags.MainButton).getUnclippedBoundsInRoot()

        // One gesture after the other, so that the list still scrolls when the button is tapped.
        composeRule.onNodeWithTag(ExploreTestTags.Root).performTouchInput {
            val x = centerX
            swipe(
                start = Offset(x, list.bottom.toPx() - 1f),
                end = Offset(x, list.top.toPx() + 1f),
                durationMillis = 50,
            )
            click(Offset(x, (button.top + button.bottom).toPx() / 2))
        }

        assertEquals(listOf(ExploreEvent.StartJourney), events)
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertDoesNotExist()
        composeRule.onNodeWithTag(ExploreTestTags.GoalRow).assertIsDisplayed()
    }

    @Test
    fun territoryPill_hasCountsOnlyWhereThePlayerIs() {
        val territory = ExploreCurrentTerritory("Kallio", discoveredCount = 4, milestoneCount = 3, claimCount = 8)
        setExploreScreen(ExploreUiState(locationState = LocationState.Locating, currentTerritory = territory))
        composeRule.onNodeWithText("Finding you…").assertIsDisplayed()
        composeRule.onNodeWithText("Kallio").assertDoesNotExist()
        composeRule.onNodeWithText("4 / 8").assertDoesNotExist()

        shownState = shownState.copy(locationState = LocationState.PermissionRequired)
        composeRule.onNodeWithText("Kallio").assertIsDisplayed()
        composeRule.onNodeWithText("4 / 8").assertDoesNotExist()

        shownState = shownState.copy(
            locationState = fixAt(HelsinkiTestCoordinates.Kallio),
            userPosition = HelsinkiTestCoordinates.Kallio,
        )
        composeRule.onNodeWithText("Kallio").assertIsDisplayed()
        composeRule.onNodeWithText("4 / 8").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Kallio, 4 of 8 stops, Milestone at 3").assertIsDisplayed()
    }

    @Test
    fun territoryPill_keepsItsCountsWithTheLargestText() = assertTerritoryCountsFit(fontScale = 2f)

    /** The largest text with everything in the Level & XP Pill. */
    @Test
    fun territoryPill_keepsItsCountsBesideTheWholeLevelPill() = assertTerritoryCountsFit(fontScale = 1.3f)

    private fun assertTerritoryCountsFit(fontScale: Float) {
        setExploreScreen(
            stateWithStops(listOf(sampleStop())).copy(
                progression = NewPlayerProgression.copy(level = ProgressionEngine.levelForXp(2_450)),
                currentTerritory = ExploreCurrentTerritory(
                    name = "Suomenlinna & Islands",
                    discoveredCount = 1,
                    milestoneCount = 1,
                    claimCount = 3,
                ),
            ),
            modifier = Modifier.size(width = 320.dp, height = 640.dp),
            fontScale = fontScale,
        )

        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText("1 / 3", useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("The count is cut off", layouts.single().didOverflowHeight)
        composeRule.onNodeWithContentDescription("Level 13, 2450 XP").assertIsDisplayed()
    }

    private fun scrollOf(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange]

    private fun openList() {
        composeRule.onNodeWithTag(ExploreTestTags.StopsLine).performClick()
        composeRule.onNodeWithTag(ExploreTestTags.StopList).assertIsDisplayed()
    }

    private fun assertInsideScreen(tag: String) {
        val node = composeRule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
        val screen = composeRule.onNodeWithTag(ExploreTestTags.Root).getUnclippedBoundsInRoot()
        assertTrue("$tag at $node is cut off by $screen", node.bottom <= screen.bottom && node.top >= screen.top)
    }

    private fun assertPanelReachesBottom() {
        val panel = composeRule.onNodeWithTag(ExploreTestTags.Panel).getUnclippedBoundsInRoot()
        val screen = composeRule.onNodeWithTag(ExploreTestTags.Root).getUnclippedBoundsInRoot()
        assertEquals(screen.bottom.value, panel.bottom.value, 1f)
    }

    private fun panelHeight() =
        composeRule.onNodeWithTag(ExploreTestTags.Panel).getUnclippedBoundsInRoot().height

    private fun setExploreScreen(
        uiState: ExploreUiState,
        modifier: Modifier = Modifier,
        fontScale: Float = 1f,
    ) {
        shownState = uiState
        composeRule.setContent { TestScreen(modifier, fontScale) }
    }

    @Composable
    private fun TestScreen(modifier: Modifier = Modifier, fontScale: Float = 1f) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            HelStopTheme {
                ExploreScreen(uiState = shownState, onEvent = events::add, modifier = modifier) { _, _ ->
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
    }

    private fun stateWithStops(stops: List<NearbyTransitItem>) = ExploreUiState(
        nearbyTransitState = NearbyTransitUiState.Content(),
        stops = ExploreStops(stops),
        userPosition = HelsinkiTestCoordinates.Kallio,
        locationState = fixAt(HelsinkiTestCoordinates.Kallio),
    )

    private fun fixAt(position: GeoPoint) =
        LocationState.Fix(position = position, accuracyMeters = 5f, timestampMillis = 1_000L)

    private fun nearbyRow(stop: NearbyTransitItem) =
        composeRule.onNodeWithTag(ExploreTestTags.nearbyStopRow(stop.location.id))

    private fun numberedStops(): List<NearbyTransitItem> = List(20) { index ->
        sampleStop().let {
            it.copy(
                location = it.location.copy(id = "HSL:$index", name = "Stop $index"),
                walkingDistanceMeters = 50 * (index + 1),
            )
        }
    }

    private fun sampleStop(): NearbyTransitItem = NearbyTransitItem(
        location = TransitLocation(
            id = "HSL:1020601",
            name = "Rautatientori",
            position = GeoPoint(latitude = 60.1712, longitude = 24.9414),
            kind = TransitLocationKind.STATION,
            modes = setOf(TransitMode.METRO, TransitMode.TRAM),
        ),
        walkingDistanceMeters = 120,
    )
}
