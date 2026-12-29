package com.proj.hslnav.ongoing

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val NOTIFICATION_TIMEOUT_MILLIS = 5_000L

/** Android drops updates of a notification when an app sends more than five in a second. */
private const val PAUSE_MILLIS = 250L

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
        // The best match comes first, but the buttons have a fixed order.
        show(tram("10", "A", "C"), tram("4", "A", "B"), tram("7", "A", "B"))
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
        assertNull("does not say what was answered", OngoingJourneyActionReceiver.answeredVehicleIds(Intent()))
    }

    @Test
    fun aButtonKeepsItsAnswerWhenTheChoicesChangeBeforeTheTap() {
        show(tram("4", "A", "B"), tram("10", "A", "C"))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        val (tram4, tram10, notSure) = answers()

        show(tram("4", "A", "B", "D"), tram("7", "A", "B", "E"))
        awaitButtons("Tram 4", "Tram 7", "Not sure")

        // Android gives equal ones the vehicles of the newest question.
        val (tram4Now, tram7, notSureNow) = answers()
        assertEquals(tram4, tram4Now)
        assertNotEquals(tram10, tram7)
        assertEquals(notSure, notSureNow)
        assertEquals(3, setOf(tram4Now, tram7, notSureNow).size)
    }

    @Test
    fun aQuestionThatWasSwipedAwayComesBackWithoutSound() {
        // Without tram 10, the ride starts a little later.
        show(tram("4", "A", "B"), tram("10", "A", "C", startMillis = -5_000L))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        assertFalse(isSilent())

        NotificationManagerCompat.from(context).cancel(OngoingJourneyNotifications.QUESTION_ID)
        awaitButtons()
        show(tram("4", "A", "B", "D"), tram("7", "A", "B", "E"))
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertTrue(isSilent())

        show()
        awaitButtons()
        show(tram("4", "A", "B", "D"), tram("7", "A", "B", "E"))
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertFalse("the question before was answered", isSilent())
    }

    @Test
    fun aQuestionAboutOtherVehiclesMakesASound() {
        show(tram("4", "A", "B"), tram("10", "A", "C"))
        awaitButtons("Tram 4", "Tram 10", "Not sure")

        show(tram("1", "C", "D"), tram("3", "C", "E"))
        awaitButtons("Tram 1", "Tram 3", "Not sure")
        assertTrue(makesSoundAgain())
    }

    @Test
    fun theNextRideIsAskedAboutWhileTheQuestionBeforeIsOpen() {
        val first = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        // The way back, with the same trams.
        val next = listOf(
            tram("4", "B", "A", startMillis = 600_000L),
            tram("10", "B", "C", startMillis = 600_000L),
        )
        showQuestions(listOf(first))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        val answersOfFirst = answers()
        NotificationManagerCompat.from(context).cancel(OngoingJourneyNotifications.QUESTION_ID)
        awaitButtons()

        showQuestions(listOf(first, next))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        assertTrue(makesSoundAgain())
        assertNotEquals(answersOfFirst, answers())

        showQuestions(listOf(first))
        await(answersOfFirst, ::answers)
        assertTrue("already asked", isSilent())
    }

    @Test
    fun theLastTimeBeforeTheRevealMakesASoundOnce() {
        val rides = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        showQuestions(listOf(rides))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        NotificationManagerCompat.from(context).cancel(OngoingJourneyNotifications.QUESTION_ID)
        awaitButtons()

        showQuestions(listOf(rides), OngoingJourneyPhase.VERIFYING)
        showQuestions(listOf(rides), OngoingJourneyPhase.ASKING)
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        assertTrue(makesSoundAgain())

        showQuestions(listOf(listOf(tram("4", "A", "B"), tram("7", "A", "C"))), OngoingJourneyPhase.ASKING)
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertTrue(isSilent())
    }

    @Test
    fun afterAndroidClosedTheApp_onlyTheLastTimeMakesASoundAgain() {
        fun showAfterRestart(rides: List<Ride>, phase: OngoingJourneyPhase) =
            showQuestions(listOf(rides), phase, OngoingJourneyNotifications(context))
        val rides = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        val changed = listOf(tram("4", "A", "B"), tram("7", "A", "C"))
        showQuestions(listOf(rides))
        awaitButtons("Tram 4", "Tram 10", "Not sure")

        showAfterRestart(changed, OngoingJourneyPhase.VERIFYING)
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertFalse(makesSoundAgain())

        showAfterRestart(rides, OngoingJourneyPhase.ASKING)
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        assertTrue(makesSoundAgain())

        // The next question, after an answer from the notification.
        showAfterRestart(changed, OngoingJourneyPhase.ASKING)
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertFalse(makesSoundAgain())
    }

    @Test
    fun buttonsStartWithTheStopWhenTheRouteIsTheSame() {
        show(tram("4", "A", "B"), tram("4", "A", "C", number = 41))

        awaitButtons("To B · tram 4", "To C · tram 4", "Not sure")
    }

    @Test
    fun theTextSaysWhenThereAreMoreChoicesThanButtons() {
        show(tram("4", "A", "B"), tram("7", "A", "C"))
        awaitButtons("Tram 4", "Tram 7", "Not sure")
        assertEquals("Choose your ride so the right stops count.", text())

        show(tram("4", "A", "B"), tram("7", "A", "C"), tram("10", "A", "D"))
        awaitText("Open the app to see all 3 choices.")
        assertEquals(listOf("Tram 4", "Tram 7", "Not sure"), buttons())
    }

    private fun show(vararg rides: Ride) = showQuestions(listOfNotNull(rides.toList().takeIf { it.isNotEmpty() }))

    /** @param rides one list for each ride with a question. */
    private fun showQuestions(
        rides: List<List<Ride>>,
        phase: OngoingJourneyPhase = OngoingJourneyPhase.TRACKING,
        notifications: OngoingJourneyNotifications = this.notifications,
    ) {
        Thread.sleep(PAUSE_MILLIS)
        notifications.syncAlerts(
            OngoingJourney(
                id = "question-test",
                startedAtEpochMillis = 0L,
                finishedAtEpochMillis = null,
                phase = phase,
                questions = rides.map { VehicleQuestion(MatchedRide(RideStatus.ONGOING, it)) },
            ),
            isInForeground = false,
        )
    }

    /** No buttons mean that there is no notification. */
    private fun awaitButtons(vararg expected: String) = await(expected.toList(), ::buttons)

    private fun awaitText(expected: String) = await(expected, ::text)

    /** Android shows notifications a little later. */
    private fun <T> await(expected: T, actual: () -> T) {
        val giveUpAt = SystemClock.elapsedRealtime() + NOTIFICATION_TIMEOUT_MILLIS
        while (actual() != expected && SystemClock.elapsedRealtime() < giveUpAt) Thread.sleep(50)
        assertEquals(expected, actual())
    }

    private fun shown(): Notification? =
        checkNotNull(context.getSystemService<NotificationManager>()).activeNotifications
            .singleOrNull { it.id == OngoingJourneyNotifications.QUESTION_ID }
            ?.notification

    private fun buttons(): List<String> = shown()?.actions.orEmpty().map { it.title.toString() }

    private fun answers(): List<PendingIntent> = shown()?.actions.orEmpty().map { it.actionIntent }

    private fun text(): String? = shown()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /** Only the summary of a group makes a sound then, and there is none. */
    private fun isSilent(): Boolean = shown()?.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY

    /** Also while the question before is still on the screen. */
    private fun makesSoundAgain(): Boolean {
        val notification = shown() ?: return false
        return !isSilent() && notification.flags and Notification.FLAG_ONLY_ALERT_ONCE == 0
    }

    private fun tram(
        route: String,
        vararg stops: String,
        startMillis: Long = 0L,
        number: Int = route.toInt(),
    ) = Ride(
        vehicle = RideVehicle(
            id = LiveVehicleId(operatorId = 40, vehicleNumber = number),
            mode = TransitMode.TRAM,
            routeId = "HSL:$route",
            routeName = route,
            directionId = 0,
            tripId = null,
            serviceDate = null,
        ),
        stops = stops.mapIndexed { index, stop ->
            RideStop(VehicleTripStop(location(stop), null), startMillis + index * 60_000L)
        },
    )

    private fun location(id: String) = TransitLocation(
        id = id,
        name = id,
        position = GeoPoint(latitude = 60.17, longitude = 24.94),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
    )
}
