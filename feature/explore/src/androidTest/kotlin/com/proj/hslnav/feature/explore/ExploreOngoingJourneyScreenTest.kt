package com.proj.hslnav.feature.explore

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
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.PlayerLocationStatus
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicle
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.RejectedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideRejectionReason
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import com.proj.hslnav.core.model.VehicleTrip
import com.proj.hslnav.core.model.VehicleTripStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreOngoingJourneyScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val stopA = VehicleTripStop(
        TransitLocation(
            "HSL:1",
            "Lasipalatsi",
            GeoPoint(60.17, 24.94),
            TransitLocationKind.STOP,
            setOf(TransitMode.TRAM),
        ),
        parentStation = null,
    )
    private val stopB = VehicleTripStop(
        TransitLocation(
            "HSL:2",
            "Kauppatori",
            GeoPoint(60.168, 24.952),
            TransitLocationKind.STOP,
            setOf(TransitMode.TRAM),
        ),
        parentStation = null,
    )

    @Test
    fun ongoingTracking_showsLivePillVehicleStatusAndFinishCta() {
        var finished = false
        val vehicle = LiveVehicle(
            id = LiveVehicleId(1, 401),
            mode = TransitMode.TRAM,
            routeId = "HSL:1004",
            routeName = "4",
            directionId = 0,
            position = GeoPoint(60.17, 24.94),
            positionSource = VehiclePositionSource.GPS,
            positionAtEpochMillis = 10_000L,
            currentStopId = stopA.location.id,
            nextStopId = stopB.location.id,
            trip = VehicleTrip("trip-4", LocalDate.of(2026, 12, 27), listOf(stopA, stopB)),
        )
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        ongoingJourney = OngoingJourney(
                            id = "live-1",
                            startedAtEpochMillis = System.currentTimeMillis() - 65_000L,
                            finishedAtEpochMillis = null,
                            phase = OngoingJourneyPhase.TRACKING,
                            currentVehicle = vehicle,
                            location = PlayerLocationStatus.AVAILABLE,
                        ),
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                    onFinishJourney = { finished = true },
                    mapContent = {},
                )
            }
        }

        composeRule.onNodeWithText("LIVE").assertIsDisplayed()
        composeRule.onNodeWithText("Tram 4, next stop Kauppatori").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.FinishJourneyButton)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(finished)
    }

    @Test
    fun ongoingTracking_afterNotSureShowsModeWithoutVehicle() {
        val notSure = Ride(vehicle = null, stops = listOf(RideStop(stopA, 1_000L)), mode = TransitMode.TRAM)
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        ongoingJourney = OngoingJourney(
                            id = "live-1",
                            startedAtEpochMillis = System.currentTimeMillis() - 65_000L,
                            finishedAtEpochMillis = null,
                            phase = OngoingJourneyPhase.TRACKING,
                            rides = listOf(MatchedRide(RideStatus.ONGOING, listOf(notSure))),
                            location = PlayerLocationStatus.AVAILABLE,
                        ),
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                    mapContent = {},
                )
            }
        }

        composeRule.onNodeWithText("On your ride").assertIsDisplayed()
        composeRule.onNodeWithText("1 stop passed").assertIsDisplayed()
        composeRule.onNodeWithText("Tram").assertIsDisplayed()
    }

    private fun tram(route: String, startMillis: Long, vararg stops: VehicleTripStop) = Ride(
        RideVehicle(LiveVehicleId(1, route.toInt()), TransitMode.TRAM, "HSL:$route", route, 0, null, null),
        stops.mapIndexed { index, stop -> RideStop(stop, startMillis + index * 60_000L) },
    )

    private fun question(vararg rides: Ride) = VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList()))

    @Composable
    private fun Questions(
        questions: List<VehicleQuestion>,
        onAnswer: (VehicleQuestion, VehicleChoice) -> Unit,
    ) = HslNavTheme {
        ExploreScreen(
            uiState = ExploreUiState(
                ongoingJourney = OngoingJourney(
                    id = "live-1",
                    startedAtEpochMillis = 1_000L,
                    finishedAtEpochMillis = 60_000L,
                    phase = OngoingJourneyPhase.ASKING,
                    questions = questions,
                    location = PlayerLocationStatus.AVAILABLE,
                ),
            ),
            onSelectModeFilter = {},
            onSelectStop = {},
            onRecenterMap = {},
            onRetry = {},
            onStartJourney = {},
            onAnswerVehicleQuestion = onAnswer,
            mapContent = {},
        )
    }

    @Test
    fun vehicleQuestionBanner_answersChoiceAndNotSureForTheLatestRide() {
        val before = question(tram("1", 1_000L, stopA, stopB), tram("3", 1_000L, stopA))
        // The best match comes first, but the choices have a fixed order.
        val latest = question(
            tram("10", 900_000L, stopA),
            tram("4", 900_000L, stopA, stopB),
            tram("7", 900_000L, stopA, stopB),
        )
        val answers = mutableListOf<Pair<VehicleQuestion, VehicleChoice>>()
        composeRule.setContent {
            Questions(listOf(before, latest)) { question, choice -> answers += question to choice }
        }

        composeRule.onNodeWithText("Which vehicle were you on?").assertIsDisplayed()
        val tram10 = composeRule.onNodeWithText("Tram 10").assertIsDisplayed()
        val tram4Or7 = composeRule.onNodeWithText("Tram 4 or 7").assertHeightIsAtLeast(48.dp)
        assertTrue(tram4Or7.getUnclippedBoundsInRoot().top < tram10.getUnclippedBoundsInRoot().top)
        tram4Or7.performClick()
        composeRule.onNodeWithText("Not sure").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(
            listOf(
                latest to VehicleChoice.Vehicles(listOf(LiveVehicleId(1, 4), LiveVehicleId(1, 7))),
                latest to VehicleChoice.NotSure,
            ),
            answers,
        )
    }

    @Test
    fun vehicleQuestionBanner_dropsAPressWhenItAsksAboutAnotherRide() {
        val first = question(tram("4", 1_000L, stopA, stopB), tram("10", 1_000L, stopA))
        val wayBack = question(tram("4", 900_000L, stopB, stopA), tram("10", 900_000L, stopB))
        var questions by mutableStateOf(listOf(first))
        val answered = mutableListOf<VehicleQuestion>()
        composeRule.setContent { Questions(questions) { question, _ -> answered += question } }

        composeRule.onNodeWithText("Tram 4").performTouchInput { down(center) }
        questions = listOf(first, wayBack)
        composeRule.onNodeWithText("Tram 4").performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(emptyList<VehicleQuestion>(), answered)

        composeRule.onNodeWithText("Tram 4").performClick()
        assertEquals(listOf(wayBack), answered)
    }

    @Test
    fun vehicleQuestionBanner_keepsAPressOnlyWhileTheChoiceIsTheSame() {
        val tram4 = tram("4", 1_000L, stopA, stopB)
        val tram7 = tram("7", 1_000L, stopA, stopB)
        val tram10 = tram("10", 1_000L, stopA)
        val together = question(tram4, tram7, tram10)
        val otherMatchFirst = question(tram7, tram4, tram10)
        val split = question(tram4, tram7.copy(stops = tram7.stops.drop(1)), tram10)
        var questions by mutableStateOf(listOf(together))
        val answers = mutableListOf<Set<LiveVehicleId>>()
        composeRule.setContent { Questions(questions) { _, choice -> answers += choice.vehicleIds.toSet() } }
        fun answersOfPress(pressed: String, next: VehicleQuestion, released: String): List<Set<LiveVehicleId>> {
            answers.clear()
            questions = listOf(together)
            composeRule.onNodeWithText(pressed).performTouchInput { down(center) }
            questions = listOf(next)
            composeRule.onNodeWithText(released).performTouchInput { up() }
            composeRule.waitForIdle()
            return answers.toList()
        }

        assertEquals(emptyList<Any>(), answersOfPress("Tram 4 or 7", split, released = "Tram 4"))
        assertEquals(
            listOf(setOf(LiveVehicleId(1, 4), LiveVehicleId(1, 7))),
            answersOfPress("Tram 4 or 7", otherMatchFirst, released = "Tram 4 or 7"),
        )
        assertEquals(
            listOf(setOf(LiveVehicleId(1, 10))),
            answersOfPress("Tram 10", split, released = "Tram 10"),
        )
    }

    @Test
    fun endedWithNoRides_explainsReasonAndDismisses() {
        var dismissed = false
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(
                        ongoingJourney = OngoingJourney(
                            id = "live-1",
                            startedAtEpochMillis = 1_000L,
                            finishedAtEpochMillis = 60_000L,
                            phase = OngoingJourneyPhase.ENDED,
                            rejected = listOf(
                                RejectedRide(
                                    vehicle = null,
                                    reason = RideRejectionReason.NO_MATCHING_VEHICLE,
                                    startedAtEpochMillis = 1_000L,
                                    endedAtEpochMillis = 60_000L,
                                ),
                            ),
                            acceptedJourneyId = null,
                        ),
                    ),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                    onDismissEndedJourney = { dismissed = true },
                    mapContent = {},
                )
            }
        }

        composeRule.onNodeWithText("No rides verified").assertIsDisplayed()
        composeRule.onNodeWithText("• Moved without a matching HSL vehicle").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.DismissEndedJourneyButton)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(dismissed)
    }

    @Test
    fun compactPhoneTrackingWithVehicleQuestion_keepsFinishCtaVisibleAndClickable() {
        var finished = false
        val tram4 = Ride(
            RideVehicle(LiveVehicleId(1, 401), TransitMode.TRAM, "HSL:1004", "4", 0, "t4", LocalDate.of(2026, 12, 27)),
            listOf(RideStop(stopA, 1_000L), RideStop(stopB, 2_000L)),
        )
        val tram10 = Ride(
            RideVehicle(
                LiveVehicleId(1, 410),
                TransitMode.TRAM,
                "HSL:1010",
                "10",
                0,
                "t10",
                LocalDate.of(2026, 12, 27),
            ),
            listOf(RideStop(stopA, 1_000L)),
        )
        composeRule.setContent {
            HslNavTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    ExploreScreen(
                        uiState = ExploreUiState(
                            ongoingJourney = OngoingJourney(
                                id = "live-1",
                                startedAtEpochMillis = System.currentTimeMillis() - 30_000L,
                                finishedAtEpochMillis = null,
                                phase = OngoingJourneyPhase.TRACKING,
                                questions = listOf(
                                    VehicleQuestion(MatchedRide(RideStatus.ONGOING, listOf(tram4, tram10))),
                                ),
                                location = PlayerLocationStatus.AVAILABLE,
                            ),
                        ),
                        onSelectModeFilter = {},
                        onSelectStop = {},
                        onRecenterMap = {},
                        onRetry = {},
                        onStartJourney = {},
                        onFinishJourney = { finished = true },
                        mapContent = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Tram 4 or tram 10?").assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.FinishJourneyButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertTrue(finished)
    }

    @Test
    fun vehicleQuestionBanner_showsLongLabelsCompletelyWithLargeText() {
        fun tram(route: String, number: Int, vararg stops: VehicleTripStop) = Ride(
            RideVehicle(LiveVehicleId(1, number), TransitMode.TRAM, "HSL:$route", route, 0, null, null),
            stops.mapIndexed { index, stop -> RideStop(stop, index * 60_000L) },
        )
        val question = VehicleQuestion(
            MatchedRide(
                RideStatus.ONGOING,
                listOf(tram("4", 1, stopA, stopB), tram("7", 2, stopA, stopB), tram("4", 3, stopB)),
            ),
        )
        composeRule.setContent {
            HslNavTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                        ExploreScreen(
                            uiState = ExploreUiState(
                                ongoingJourney = OngoingJourney(
                                    id = "live-1",
                                    startedAtEpochMillis = 1_000L,
                                    finishedAtEpochMillis = 60_000L,
                                    phase = OngoingJourneyPhase.ASKING,
                                    questions = listOf(question),
                                    location = PlayerLocationStatus.AVAILABLE,
                                ),
                            ),
                            onSelectModeFilter = {},
                            onSelectStop = {},
                            onRecenterMap = {},
                            onRetry = {},
                            onStartJourney = {},
                            mapContent = {},
                        )
                    }
                }
            }
        }

        val label = composeRule.onNodeWithText("Tram 4 or 7 · from Lasipalatsi to Kauppatori", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue("needs more than one line", layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
    }

    @Test
    fun markProblem_isConfirmedDuringAnOngoingJourney() {
        var markCount = 0
        composeRule.setContent {
            HslNavTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    ExploreScreen(
                        uiState = ExploreUiState(
                            canMarkProblem = true,
                            ongoingJourney = OngoingJourney(
                                id = "live-1",
                                startedAtEpochMillis = System.currentTimeMillis() - 15_000L,
                                finishedAtEpochMillis = null,
                                phase = OngoingJourneyPhase.TRACKING,
                                location = PlayerLocationStatus.AVAILABLE,
                            ),
                        ),
                        onSelectModeFilter = {},
                        onSelectStop = {},
                        onRecenterMap = {},
                        onRetry = {},
                        onStartJourney = {},
                        onMarkProblem = { markCount++ },
                        mapContent = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.MarkProblemButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).assertIsDisplayed()
        composeRule.onNodeWithText("Problem marked").assertIsDisplayed()
        assertEquals(1, markCount)
    }

    @Test
    fun markProblem_isHiddenWhenReportsAreOff() {
        composeRule.setContent {
            HslNavTheme {
                ExploreScreen(
                    uiState = ExploreUiState(canMarkProblem = false),
                    onSelectModeFilter = {},
                    onSelectStop = {},
                    onRecenterMap = {},
                    onRetry = {},
                    onStartJourney = {},
                    mapContent = {},
                )
            }
        }

        composeRule.onNodeWithTag(ExploreTestTags.RecenterButton).assertIsDisplayed()
        composeRule.onNodeWithTag(ExploreTestTags.MarkProblemButton).assertDoesNotExist()
    }
}
