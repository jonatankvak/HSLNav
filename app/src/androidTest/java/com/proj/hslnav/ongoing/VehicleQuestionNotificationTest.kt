package com.proj.hslnav.ongoing

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.proj.hslnav.core.data.ongoing.OngoingJourney
import com.proj.hslnav.core.data.ongoing.OngoingJourneyPhase
import com.proj.hslnav.core.data.ongoing.VehicleQuestion
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.MatchedRide
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.model.RideStatus
import com.proj.hslnav.core.model.RideStop
import com.proj.hslnav.core.model.RideVehicle
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehicleTripStop
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val NOTIFICATION_TIMEOUT_MILLIS = 5_000L

@RunWith(AndroidJUnit4::class)
class VehicleQuestionNotificationTest {
    @get:Rule
    val notificationPermissionRule: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GrantPermissionRule.grant()
        }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = OngoingJourneyNotifications(context)

    @After
    fun tearDown() = notifications.clearAlerts()

    @Test
    fun theButtonsNameEveryRouteAndChangeWhenTheVehiclesGoDifferentWays() {
        val tram10 = tram("10", "A", "C")

        show(tram("4", "A", "B"), tram10, tram("7", "A", "B"))
        awaitButtons("Tram 4 or 7", "Tram 10", "Not sure")

        show(tram("4", "A", "B", "D"), tram("7", "A", "B", "E"))
        awaitButtons("Tram 4", "Tram 7", "Not sure")
    }

    @Test
    fun aButtonAnswersWithEveryVehicleBehindIt() {
        listOf(listOf(LiveVehicleId(40, 4), LiveVehicleId(90, 7)), emptyList()).forEach { vehicleIds ->
            val intent = OngoingJourneyActionReceiver.answerIntent(context, 1_000L, vehicleIds)

            assertEquals(vehicleIds, OngoingJourneyActionReceiver.answeredVehicleIds(intent))
        }
    }

    private fun show(vararg rides: Ride) = notifications.syncAlerts(
        OngoingJourney(
            id = "question-test",
            startedAtEpochMillis = 0L,
            finishedAtEpochMillis = null,
            phase = OngoingJourneyPhase.TRACKING,
            questions = listOf(VehicleQuestion(MatchedRide(RideStatus.ONGOING, rides.toList()))),
        ),
        isInForeground = false,
    )

    /** Android shows notifications a little later. */
    private fun awaitButtons(vararg expected: String) {
        val giveUpAt = SystemClock.elapsedRealtime() + NOTIFICATION_TIMEOUT_MILLIS
        while (buttons() != expected.toList() && SystemClock.elapsedRealtime() < giveUpAt) Thread.sleep(50)
        assertEquals(expected.toList(), buttons())
    }

    private fun buttons(): List<String> =
        checkNotNull(context.getSystemService<NotificationManager>()).activeNotifications
            .singleOrNull { it.id == OngoingJourneyNotifications.QUESTION_ID }
            ?.notification?.actions.orEmpty().map { it.title.toString() }

    private fun tram(route: String, vararg stops: String) = Ride(
        vehicle = RideVehicle(
            id = LiveVehicleId(operatorId = 40, vehicleNumber = route.toInt()),
            mode = TransitMode.TRAM,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = null,
            serviceDate = null,
        ),
        stops = stops.mapIndexed { index, stop -> RideStop(VehicleTripStop(location(stop), null), index * 60_000L) },
    )

    private fun location(id: String) = TransitLocation(
        id = id,
        name = id,
        position = GeoPoint(latitude = 60.17, longitude = 24.94),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
    )
}
