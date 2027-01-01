package com.helstop.feature.explore

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.helstop.core.location.LocationState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExploreLocationAccessTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val phone = ScriptedPhone()
    private lateinit var context: ScriptedContext
    private lateinit var activity: ScriptedActivity
    private var locationState: LocationState by mutableStateOf(LocationState.Locating)
    private val calls = mutableListOf<String>()
    private var request: (ExploreEvent.LocationRequest) -> Unit = {}
    private lateinit var journeyAccess: JourneyLocationAccess

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = ScriptedContext(instrumentation.targetContext, phone)
        // An Activity can only be created on the main thread.
        instrumentation.runOnMainSync { activity = ScriptedActivity(phone) }
    }

    @Test
    fun missingPermission_isRequestedOnlyOnce() {
        composeRule.setContent { LocationAccess() }
        composeRule.runOnIdle { assertEquals(0, phone.dialogs.size) }

        locationState = LocationState.PermissionRequired
        composeRule.waitForIdle()
        locationState = LocationState.Locating
        composeRule.waitForIdle()
        locationState = LocationState.PermissionRequired

        composeRule.runOnIdle {
            assertEquals(listOf(LocationDialog), phone.dialogs)
            assertEquals(listOf(ACCESS_CHANGE), calls)
        }
    }

    @Test
    fun recreatedScreen_doesNotRequestAgain() {
        val restorationTester = StateRestorationTester(composeRule)
        locationState = LocationState.PermissionRequired
        restorationTester.setContent { LocationAccess() }
        composeRule.runOnIdle { assertEquals(1, phone.dialogs.size) }

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.runOnIdle { assertEquals(1, phone.dialogs.size) }
    }

    @Test
    fun permissionDeniedOnAnEarlierVisit_isNotRequestedWithoutATap() {
        phone.deniedOnce += ACCESS_COARSE_LOCATION
        locationState = LocationState.PermissionRequired
        composeRule.setContent { LocationAccess() }

        composeRule.runOnIdle { assertEquals(0, phone.dialogs.size) }
    }

    @Test
    fun allowLocation_requestsAgainAndStaysInTheAppWhenCancelled() {
        locationState = LocationState.PermissionRequired
        composeRule.setContent { LocationAccess() }

        tap(ExploreEvent.AllowLocation)

        composeRule.runOnIdle {
            assertEquals(listOf(LocationDialog, LocationDialog), phone.dialogs)
            assertEquals(listOf(ACCESS_CHANGE, ACCESS_CHANGE), calls)
            assertEquals(emptyList<String>(), phone.openedSettings)
        }
    }

    @Test
    fun allowLocation_opensSettingsOnlyWhenAndroidNoLongerShowsTheDialog() {
        locationState = LocationState.PermissionRequired
        composeRule.setContent { LocationAccess() }

        phone.answer = {
            deniedOnce += LocationDialog
            deny(it)
        }
        tap(ExploreEvent.AllowLocation)
        composeRule.runOnIdle { assertEquals(emptyList<String>(), phone.openedSettings) }

        // The second denial is final, but the player has just answered a dialog.
        phone.answer = {
            deniedOnce.clear()
            deny(it)
        }
        tap(ExploreEvent.AllowLocation)
        composeRule.runOnIdle { assertEquals(emptyList<String>(), phone.openedSettings) }

        tap(ExploreEvent.AllowLocation)
        composeRule.runOnIdle { assertEquals(listOf(APP_SETTINGS), phone.openedSettings) }
    }

    @Test
    fun allowLocation_acceptsApproximateLocation() {
        locationState = LocationState.PermissionRequired
        composeRule.setContent { LocationAccess() }

        phone.answer = { grantOnly(ACCESS_COARSE_LOCATION, it) }
        tap(ExploreEvent.AllowLocation)

        composeRule.runOnIdle { assertEquals(emptyList<String>(), phone.openedSettings) }
    }

    @Test
    fun startJourney_withPreciseLocationAndNotifications_startsWithoutADialog() {
        phone.granted += setOf(ACCESS_FINE_LOCATION, POST_NOTIFICATIONS)
        composeRule.setContent { LocationAccess() }

        tap(ExploreEvent.StartJourney)

        composeRule.runOnIdle {
            assertEquals(0, phone.dialogs.size)
            assertEquals(listOf(READY_TO_START), calls)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 33)
    fun startJourney_asksForNotificationsOnceAfterPreciseLocationAndStartsWhenDeclined() {
        composeRule.setContent { LocationAccess() }

        phone.answer = { if (POST_NOTIFICATIONS in it) deny(it) else grant(it) }
        tap(ExploreEvent.StartJourney)
        composeRule.runOnIdle {
            assertEquals(listOf(LocationDialog, listOf(POST_NOTIFICATIONS)), phone.dialogs)
            assertEquals(listOf(ACCESS_CHANGE, READY_TO_START), calls)
        }

        tap(ExploreEvent.StartJourney)
        composeRule.runOnIdle {
            assertEquals(2, phone.dialogs.size)
            assertEquals(listOf(ACCESS_CHANGE, READY_TO_START, READY_TO_START), calls)
        }
    }

    @Test
    fun startJourney_withOnlyApproximateLocation_requiresPreciseLocation() {
        composeRule.setContent { LocationAccess() }

        phone.answer = { grantOnly(ACCESS_COARSE_LOCATION, it) }
        tap(ExploreEvent.StartJourney)

        composeRule.runOnIdle {
            assertEquals(listOf(LocationDialog), phone.dialogs)
            assertEquals(listOf(ACCESS_CHANGE, REQUIRE_PRECISE), calls)
        }
    }

    @Test
    fun startJourney_whenCancelled_changesNothing() {
        composeRule.setContent { LocationAccess() }

        tap(ExploreEvent.StartJourney)

        composeRule.runOnIdle { assertEquals(listOf(ACCESS_CHANGE), calls) }
    }

    @Test
    fun startJourney_afterAFinalDenial_explainsEveryTimeAndThenOpensSettings() {
        composeRule.setContent { LocationAccess() }
        phone.answer = { deny(it) }

        tap(ExploreEvent.StartJourney)
        composeRule.runOnIdle {
            assertEquals(listOf(ACCESS_CHANGE, REQUIRE_PRECISE), calls)
            assertEquals(emptyList<String>(), phone.openedSettings)
        }

        tap(ExploreEvent.StartJourney)
        composeRule.runOnIdle {
            assertEquals(listOf(ACCESS_CHANGE, REQUIRE_PRECISE, ACCESS_CHANGE, REQUIRE_PRECISE), calls)
            assertEquals(listOf(APP_SETTINGS), phone.openedSettings)
        }
    }

    @Test
    fun startJourney_whileAndroidStillShowsTheDialog_neverOpensSettings() {
        phone.deniedOnce += ACCESS_FINE_LOCATION
        composeRule.setContent { LocationAccess() }
        phone.answer = { deny(it) }

        repeat(2) { tap(ExploreEvent.StartJourney) }

        composeRule.runOnIdle {
            assertEquals(2, phone.dialogs.size)
            assertEquals(emptyList<String>(), phone.openedSettings)
        }
    }

    @Test
    fun allowPreciseLocation_neverStartsAnotherJourney() {
        composeRule.setContent { LocationAccess() }

        phone.answer = { grantOnly(ACCESS_COARSE_LOCATION, it) }
        allowPrecise()
        phone.answer = { grant(it) }
        allowPrecise()

        composeRule.runOnIdle {
            assertEquals(listOf(LocationDialog, LocationDialog), phone.dialogs)
            assertEquals(listOf(ACCESS_CHANGE, ACCESS_CHANGE), calls)
            assertEquals(emptyList<String>(), phone.openedSettings)
        }
    }

    @Test
    fun allowPreciseLocation_afterAFinalDenial_opensSettingsAlsoOnARecreatedScreen() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { LocationAccess() }
        phone.answer = { deny(it) }
        allowPrecise()
        composeRule.runOnIdle { assertEquals(emptyList<String>(), phone.openedSettings) }

        restorationTester.emulateSavedInstanceStateRestore()
        allowPrecise()

        composeRule.runOnIdle {
            assertEquals(listOf(APP_SETTINGS), phone.openedSettings)
            assertEquals(listOf(ACCESS_CHANGE, ACCESS_CHANGE), calls)
        }
    }

    @Test
    fun turnOnLocation_opensTheLocationSettings() {
        composeRule.setContent { LocationAccess() }

        tap(ExploreEvent.TurnOnLocation)

        composeRule.runOnIdle {
            assertEquals(listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS), phone.openedSettings)
            assertEquals(0, phone.dialogs.size)
        }
    }

    @Test
    fun duringAJourney_turnOnOpensTheLocationSettings() {
        composeRule.setContent { LocationAccess() }

        composeRule.runOnIdle { journeyAccess.turnOn() }

        composeRule.runOnIdle {
            assertEquals(listOf(Settings.ACTION_LOCATION_SOURCE_SETTINGS), phone.openedSettings)
        }
    }

    private fun tap(event: ExploreEvent.LocationRequest) = composeRule.runOnIdle { request(event) }

    private fun allowPrecise() = composeRule.runOnIdle { journeyAccess.allowPrecise() }

    @Composable
    private fun LocationAccess() {
        CompositionLocalProvider(
            LocalActivityResultRegistryOwner provides phone,
            LocalActivity provides activity,
            LocalContext provides context,
        ) {
            request = rememberExploreLocationAccess(
                locationState = locationState,
                onAccessChange = { calls += ACCESS_CHANGE },
                onReadyToStart = { calls += READY_TO_START },
                onRequirePreciseLocation = { calls += REQUIRE_PRECISE },
            )
            journeyAccess = rememberJourneyLocationAccess(onAccessChange = { calls += ACCESS_CHANGE })
        }
    }

    private companion object {
        const val ACCESS_CHANGE = "access change"
        const val READY_TO_START = "ready to start"
        const val REQUIRE_PRECISE = "require precise location"
        const val APP_SETTINGS = Settings.ACTION_APPLICATION_DETAILS_SETTINGS

        val LocationDialog = listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
    }
}

/** Answers permission requests as the test tells it to, instead of showing the system dialog. */
private class ScriptedPhone : ActivityResultRegistry(), ActivityResultRegistryOwner {
    val dialogs = mutableListOf<List<String>>()
    val openedSettings = mutableListOf<String?>()
    val granted = mutableSetOf<String>()

    /** The permissions that Android recommends explaining before asking again. */
    val deniedOnce = mutableSetOf<String>()

    /** Cancels every request until a test sets it. */
    var answer: ScriptedPhone.(List<String>) -> Map<String, Boolean> = { emptyMap() }

    override val activityResultRegistry: ActivityResultRegistry = this

    fun deny(permissions: List<String>) = permissions.associateWith { false }

    fun grant(permissions: List<String>): Map<String, Boolean> {
        granted += permissions
        return permissions.associateWith { true }
    }

    fun grantOnly(permission: String, permissions: List<String>): Map<String, Boolean> {
        granted += permission
        return permissions.associateWith { it == permission }
    }

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        val permissions = (input as Array<*>).map { it as String }
        dialogs += permissions
        @Suppress("UNCHECKED_CAST")
        dispatchResult(requestCode, answer(permissions) as O)
    }
}

private class ScriptedContext(base: Context, private val phone: ScriptedPhone) : ContextWrapper(base) {
    override fun checkPermission(permission: String, pid: Int, uid: Int): Int =
        if (permission in phone.granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED

    override fun startActivity(intent: Intent) {
        phone.openedSettings += intent.action
    }
}

private class ScriptedActivity(private val phone: ScriptedPhone) : Activity() {
    override fun shouldShowRequestPermissionRationale(permission: String): Boolean = permission in phone.deniedOnce
}
