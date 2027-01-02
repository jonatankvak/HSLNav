package com.helstop.feature.explore

import com.helstop.core.location.LocationState
import com.helstop.core.model.TransitMode
import com.helstop.core.testing.fixtures.HelsinkiTestCoordinates
import com.helstop.core.testing.fixtures.lasipalatsiStop
import com.helstop.core.testing.fixtures.rautatientoriStation
import com.helstop.core.testing.fixtures.sampleCentralHelsinkiNearbyItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreUiStateTest {
    private val stops = ExploreStops(
        visibleItems = sampleCentralHelsinkiNearbyItems(),
        discoveryTimes = mapOf(rautatientoriStation().id to 1_000L),
    )

    @Test
    fun nowRow_isTheSelectedStopThenTheGoalThenNothing() {
        val challenge = checkNotNull(NewPlayerProgression.activeSuggestedChallenge)
        val withChallenge = ExploreUiState(stops = stops)
        val withSelection = withChallenge.copy(selectedStopId = lasipalatsiStop().id)
        val allDone = ExploreUiState(progression = NewPlayerProgression.copy(activeSuggestedChallenge = null))
        val achievement = NewPlayerProgression.achievements.first()
        val withAchievement = allDone.copy(progression = allDone.progression.copy(nextAchievement = achievement))

        assertEquals(
            ExploreNowRow.Goal(
                eyebrow = "Suggested challenge",
                title = challenge.title,
                currentCount = challenge.currentCount,
                targetCount = challenge.targetCount,
                xpReward = challenge.xpReward,
            ),
            withChallenge.nowRow,
        )
        assertEquals(
            lasipalatsiStop().id,
            (withSelection.nowRow as ExploreNowRow.SelectedStop).stop.item.location.id,
        )
        assertEquals(
            ExploreNowRow.Goal(
                eyebrow = "Next achievement",
                title = achievement.title,
                currentCount = achievement.currentCount,
                targetCount = achievement.targetCount,
                xpReward = achievement.xpReward,
            ),
            withAchievement.nowRow,
        )
        assertNull(allDone.nowRow)
    }

    @Test
    fun notice_isTheOneThatMattersMost() {
        val outside = LocationState.Fix(HelsinkiTestCoordinates.OutsideHslServiceArea, 5f, 1_000L)
        val inside = outside.copy(position = HelsinkiTestCoordinates.Kallio)
        fun noticeOf(state: LocationState, startNotice: ExploreNotice? = null) = ExploreUiState(
            locationState = state,
            userPosition = HelsinkiTestCoordinates.Kallio.takeIf { state == inside },
            startNotice = startNotice,
        ).notice

        assertNull(noticeOf(LocationState.Locating))
        assertNull(noticeOf(inside))
        assertEquals(ExploreNotice.OUTSIDE_HSL_AREA, noticeOf(outside))
        val failed = ExploreNotice.START_FAILED
        listOf(LocationState.Locating, inside, outside).forEach { assertEquals(failed, noticeOf(it, failed)) }
        assertEquals(ExploreNotice.LOCATION_NOT_ALLOWED, noticeOf(LocationState.PermissionRequired, failed))
        assertEquals(ExploreNotice.LOCATION_OFF, noticeOf(LocationState.ProviderDisabled, failed))
    }

    @Test
    fun nowRow_showsANoticeUnlessAStopIsSelected() {
        val state = ExploreUiState(stops = stops, locationState = LocationState.ProviderDisabled)
        assertEquals(ExploreNowRow.Notice(ExploreNotice.LOCATION_OFF), state.nowRow)

        val withSelection = state.copy(selectedStopId = lasipalatsiStop().id)
        assertTrue(withSelection.nowRow is ExploreNowRow.SelectedStop)
        assertEquals("The big button stays the same", ExploreNotice.LOCATION_OFF, withSelection.notice)
    }

    @Test
    fun stopsLine_countsTheStopsAndSaysHowCurrentTheyAre() {
        fun lineOf(freshness: StopsFreshness, isCityPreview: Boolean = false) = ExploreUiState(
            nearbyTransitState = NearbyTransitUiState.Content(freshness),
            stops = stops,
            userPosition = if (isCityPreview) null else HelsinkiTestCoordinates.Kallio,
        ).stopsLine as ExploreStopsLine.Stops

        fun textsOf(line: ExploreStopsLine.Stops) = listOf(line.title, line.statusText, line.refreshLabel)

        assertEquals(listOf("2 stops nearby", "1 new", null), textsOf(lineOf(StopsFreshness.CURRENT)))
        assertEquals(listOf("2 stops nearby", "Offline", "Refresh"), textsOf(lineOf(StopsFreshness.OFFLINE)))
        assertEquals(
            listOf("2 stops nearby", "Still offline", "Try again"),
            textsOf(lineOf(StopsFreshness.STILL_OFFLINE)),
        )
        assertEquals(
            listOf("2 stops in central Helsinki", null, null),
            textsOf(lineOf(StopsFreshness.CURRENT, isCityPreview = true)),
        )
        assertEquals("1 stop nearby", lineOf(StopsFreshness.CURRENT).copy(count = 1).title)
        assertNull(lineOf(StopsFreshness.CURRENT).copy(newCount = 0).statusText)
    }

    @Test
    fun stopsLine_explainsWhyThereAreNoStops() {
        fun lineOf(state: NearbyTransitUiState, modeFilter: TransitMode? = null) =
            ExploreUiState(nearbyTransitState = state, selectedModeFilter = modeFilter).stopsLine

        val noInternet = ExploreStopsLine.Problem(
            title = "Can't load stops",
            text = "Check your internet connection.",
            solution = ExploreStopsLine.Solution.TRY_AGAIN,
        )
        assertEquals(ExploreStopsLine.Loading, lineOf(NearbyTransitUiState.Loading))
        assertEquals(noInternet, lineOf(NearbyTransitUiState.Error(isInternetProblem = true)))
        assertEquals(
            noInternet.copy(text = "Something went wrong on our side."),
            lineOf(NearbyTransitUiState.Error(isInternetProblem = false)),
        )
        assertEquals(
            ExploreStopsLine.Problem(
                title = "No stops nearby",
                text = "There are no HSL stops close to you.",
                solution = ExploreStopsLine.Solution.TRY_AGAIN,
            ),
            lineOf(NearbyTransitUiState.Empty),
        )
        assertEquals(
            ExploreStopsLine.Problem(
                title = "No ferry stops nearby",
                text = "Other stops are close by.",
                solution = ExploreStopsLine.Solution.SHOW_ALL_MODES,
            ),
            lineOf(NearbyTransitUiState.Content(), TransitMode.FERRY),
        )
    }
}
