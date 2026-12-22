package com.proj.hslnav.feature.explore

import android.app.Activity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.location.LocationState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocationPermissionRequestTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val registry = CancellingResultRegistry()
    private var locationState: LocationState by mutableStateOf(LocationState.Locating)
    private var resultCount = 0
    private var requestPermission: () -> Unit = {}

    @Test
    fun missingPermission_isRequestedOnlyOnce() {
        composeRule.setContent { PermissionRequest() }
        composeRule.runOnIdle { assertEquals(0, registry.launchCount) }

        locationState = LocationState.PermissionRequired
        composeRule.waitForIdle()
        locationState = LocationState.Locating
        composeRule.waitForIdle()
        locationState = LocationState.PermissionRequired

        composeRule.runOnIdle {
            assertEquals(1, registry.launchCount)
            assertEquals(1, resultCount)
        }
    }

    @Test
    fun recreatedScreen_doesNotRequestAgain() {
        val restorationTester = StateRestorationTester(composeRule)
        locationState = LocationState.PermissionRequired
        restorationTester.setContent { PermissionRequest() }
        composeRule.runOnIdle { assertEquals(1, registry.launchCount) }

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.runOnIdle { assertEquals(1, registry.launchCount) }
    }

    @Test
    fun allowLocation_requestsAgain() {
        locationState = LocationState.PermissionRequired
        composeRule.setContent { PermissionRequest() }

        composeRule.runOnIdle { requestPermission() }

        composeRule.runOnIdle {
            assertEquals(2, registry.launchCount)
            assertEquals(2, resultCount)
        }
    }

    @Composable
    private fun PermissionRequest() {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
            requestPermission = rememberLocationPermissionRequest(locationState, onResult = { resultCount++ })
        }
    }
}

/** Cancels every permission request instead of showing the system dialog. */
private class CancellingResultRegistry : ActivityResultRegistry(), ActivityResultRegistryOwner {
    var launchCount = 0
        private set

    override val activityResultRegistry: ActivityResultRegistry = this

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        launchCount++
        dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
    }
}
