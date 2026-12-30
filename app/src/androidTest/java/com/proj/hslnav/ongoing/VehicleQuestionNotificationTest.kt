package com.proj.hslnav.ongoing

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.proj.hslnav.core.data.ongoing.VehicleChoice
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.Ride
import com.proj.hslnav.core.testing.fixtures.sampleJourneyWithQuestions
import com.proj.hslnav.core.testing.fixtures.sampleTramRide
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
    fun tearDown() = notifications.clear(OngoingJourneyAlert.QUESTION)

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
        val twoVehicles = VehicleChoice.Vehicles(listOf(LiveVehicleId(40, 4), LiveVehicleId(90, 7)))
        listOf(twoVehicles, VehicleChoice.NotSure).forEach { choice ->
            val intent = OngoingJourneyActionReceiver.answerIntent(context, 1_000L, choice)

            assertEquals(choice, OngoingJourneyActionReceiver.answeredChoice(intent))
        }
        assertNull("does not say what was answered", OngoingJourneyActionReceiver.answeredChoice(Intent()))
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
    fun theSameVehiclesInAnotherRideGetOtherAnswers() {
        val first = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        val wayBack = listOf(
            tram("4", "B", "A", startMillis = 600_000L),
            tram("10", "B", "C", startMillis = 600_000L),
        )
        showQuestions(listOf(first))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        val answersOfFirst = answers()

        showQuestions(listOf(first, wayBack))
        await(true) { answers().size == 3 && answers().none(answersOfFirst::contains) }

        showQuestions(listOf(first))
        await(answersOfFirst, ::answers)
    }

    /** When a question makes a sound is tested in OngoingJourneyAlertsTest. */
    @Test
    fun androidGetsWhetherAQuestionMakesASound() {
        val rides = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        showQuestions(listOf(rides), isSilent = true)
        await(true, ::isSilent)

        showQuestions(listOf(rides), onlyAlertOnce = true)
        await(false, ::isSilent)
        assertTrue(isOnlyAlertOnce())

        showQuestions(listOf(rides))
        await(false, ::isOnlyAlertOnce)
        assertFalse(isSilent())
    }

    @Test
    fun afterAndroidClosedTheApp_theQuestionOnTheScreenTellsIfItWasTheLastTime() {
        val afterRestart = OngoingJourneyNotifications(context)
        val rides = listOf(tram("4", "A", "B"), tram("10", "A", "C"))
        showQuestions(listOf(rides))
        awaitButtons("Tram 4", "Tram 10", "Not sure")
        assertFalse(afterRestart.isLastTimeQuestionOnScreen())

        showQuestions(listOf(rides), isLastTime = true)
        await(true, afterRestart::isLastTimeQuestionOnScreen)

        afterRestart.clear(OngoingJourneyAlert.QUESTION)
        await(false, afterRestart::isLastTimeQuestionOnScreen)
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

    private fun show(vararg rides: Ride) = showQuestions(listOf(rides.toList()))

    /** @param rides one list for each ride with a question. */
    private fun showQuestions(
        rides: List<List<Ride>>,
        isLastTime: Boolean = false,
        isSilent: Boolean = false,
        onlyAlertOnce: Boolean = false,
    ) {
        Thread.sleep(PAUSE_MILLIS)
        val question = checkNotNull(sampleJourneyWithQuestions(undecided = rides).activeQuestion)
        notifications.showQuestion(QuestionAlert(question, isLastTime, isSilent, onlyAlertOnce))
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
            .singleOrNull { it.id == OngoingJourneyAlert.QUESTION.notificationId }
            ?.notification

    private fun buttons(): List<String> = shown()?.actions.orEmpty().map { it.title.toString() }

    private fun answers(): List<PendingIntent> = shown()?.actions.orEmpty().map { it.actionIntent }

    private fun text(): String? = shown()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /** Only the summary of a group makes a sound then, and there is none. */
    private fun isSilent(): Boolean = shown()?.groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY

    private fun isOnlyAlertOnce(): Boolean = shown().let { notification ->
        notification != null && notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
    }

    private fun tram(
        route: String,
        vararg stops: String,
        startMillis: Long = 0L,
        number: Int = route.toInt(),
    ) = sampleTramRide(route, *stops, startedAtEpochMillis = startMillis, vehicleNumber = number)
}
