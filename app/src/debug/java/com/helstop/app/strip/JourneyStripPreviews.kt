package com.helstop.app.strip

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.helstop.app.navigation.HelStopBottomBar
import com.helstop.app.navigation.TopLevelDestination
import com.helstop.core.data.ongoing.LocationProblemCause
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.core.data.ongoing.VehicleQuestion
import com.helstop.core.data.ongoing.VehicleRoute
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.LiveVehicleId
import com.helstop.core.model.MatchedRide
import com.helstop.core.model.Ride
import com.helstop.core.model.RideStatus
import com.helstop.core.model.RideStop
import com.helstop.core.model.RideVehicle
import com.helstop.core.model.TransitLocation
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import com.helstop.core.model.VehicleTripStop

// Previews live in the debug source set so they (and ui-tooling) never ship in release builds.

@Preview(showBackground = true, widthDp = 390)
@Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun JourneyStripPreview(@PreviewParameter(StripStates::class) uiState: JourneyStripUiState) {
    HelStopTheme {
        Column {
            JourneyStrip(uiState = uiState, isOnExplore = true, onEvent = {})
            HelStopBottomBar(selectedTab = TopLevelDestination.Explore, onSelectTab = {})
        }
    }
}

/** Every state of `DESIGN.md` §7.2. */
private class StripStates : PreviewParameterProvider<JourneyStripUiState> {
    private val tram3 = VehicleRoute(TransitMode.TRAM, "3")
    private val riding = OngoingJourneyStatus.Riding(
        route = tram3,
        mode = TransitMode.TRAM,
        nextStopName = "Kaisaniemenkatu",
        lastStopName = null,
        passedStopCount = 1,
        isBetweenStops = true,
        isOffline = false,
    )

    override val values: Sequence<JourneyStripUiState> = sequenceOf(
        shown(OngoingJourneyStatus.Looking(isOffline = false)),
        shown(riding),
        shown(riding, JourneyStripView.EXPANDED),
        shown(riding, JourneyStripView.FINISH_WARNING),
        shown(riding.copy(isOffline = true)),
        shown(riding.copy(route = null, nextStopName = null, isBetweenStops = false)),
        shown(OngoingJourneyStatus.GotOff(tram3, TransitMode.TRAM, stopCount = 3)),
        shown(asking(tram("3", "Töölön halli"), tram("6", "Hakaniemi"))),
        shown(asking(tram("4", "Munkkiniemi"), tram("4", "Katajanokka", number = 40), tram("10", "Kirurgi"))),
        shown(OngoingJourneyStatus.LocationProblem(LocationProblemCause.TURNED_OFF)),
        shown(OngoingJourneyStatus.LocationProblem(LocationProblemCause.APPROXIMATE_ONLY)),
        shown(OngoingJourneyStatus.Checking),
        shown(OngoingJourneyStatus.WaitingForInternet),
        shown(OngoingJourneyStatus.RewardsReady),
        shown(OngoingJourneyStatus.NothingCounted(listOf("No HSL vehicle moved along with you."), hasPath = true)),
    )

    private fun shown(status: OngoingJourneyStatus, view: JourneyStripView = JourneyStripView.COLLAPSED) =
        JourneyStripUiState(startedAtEpochMillis = System.currentTimeMillis() - 131_000L, status = status, view = view)

    private fun asking(vararg rides: Ride) = OngoingJourneyStatus.Asking(
        question = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList())),
        isBeforeReveal = false,
    )

    private fun tram(route: String, lastStop: String, number: Int = route.toInt()) = Ride(
        vehicle = RideVehicle(LiveVehicleId(40, number), TransitMode.TRAM, "HSL:$route", route, 0, null, null),
        stops = listOf("Lasipalatsi", lastStop).map { name ->
            val stop = TransitLocation(
                id = name,
                name = name,
                position = GeoPoint(60.17, 24.94),
                kind = TransitLocationKind.STOP,
                modes = setOf(TransitMode.TRAM),
            )
            RideStop(VehicleTripStop(stop, parentStation = null), visitedAtEpochMillis = 0L)
        },
    )
}
