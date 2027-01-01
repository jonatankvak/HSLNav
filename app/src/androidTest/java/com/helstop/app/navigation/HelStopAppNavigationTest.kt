package com.helstop.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.feature.explore.navigation.ExploreDestination
import com.helstop.feature.journey.navigation.JourneyHistoryDestination
import com.helstop.feature.profile.navigation.ProfileDestination
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

class NavScopedCounterViewModel : ViewModel() {
    val instanceId: Int = nextInstanceId.incrementAndGet()

    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    fun increment() {
        _count.update { it + 1 }
    }

    override fun onCleared() {
        clearedInstanceIds += instanceId
    }

    companion object {
        private val nextInstanceId = AtomicInteger(0)
        val clearedInstanceIds = CopyOnWriteArrayList<Int>()

        fun resetTracking() {
            nextInstanceId.set(0)
            clearedInstanceIds.clear()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class HelStopAppNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Serializable
    private data object FullScreenRecordingStub

    @Before
    fun setUp() {
        NavScopedCounterViewModel.resetTracking()
    }

    @Test
    fun topLevelTabSwitching_updatesSelectionAndPreservesViewModelAndUiState() {
        val observedExploreIds = mutableListOf<Int>()
        val observedJourneysIds = mutableListOf<Int>()

        composeRule.setContent {
            HelStopTheme {
                val navController = rememberNavController()
                HelStopAppShell(
                    navController = navController,
                    journeyStrip = {},
                    graphBuilder = {
                        composable<ExploreDestination> {
                            StatefulTabStub(
                                label = "ExploreStub",
                                onInstanceObserved = { observedExploreIds += it },
                            )
                        }
                        composable<JourneyHistoryDestination> {
                            StatefulTabStub(
                                label = "JourneysStub",
                                onInstanceObserved = { observedJourneysIds += it },
                            )
                        }
                        composable<ProfileDestination> {
                            Text("ProfileStub")
                        }
                    },
                )
            }
        }

        // Starts on Explore with count 0; increment both ViewModel and rememberSaveable state
        composeRule.onNodeWithText("ExploreStub: ui=0 vm=0").assertIsDisplayed()
        bottomTab("Explore").assertIsSelected()
        composeRule.onNodeWithTag("increment_ExploreStub").performClick()
        composeRule.onNodeWithText("ExploreStub: ui=1 vm=1").assertIsDisplayed()

        // Switch to Journeys; gets a distinct NavBackStackEntry-scoped ViewModel
        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("JourneysStub: ui=0 vm=0").assertIsDisplayed()
        bottomTab("Journeys").assertIsSelected()
        bottomTab("Explore").assertIsNotSelected()
        composeRule.onNodeWithTag("increment_JourneysStub").performClick()
        composeRule.onNodeWithText("JourneysStub: ui=1 vm=1").assertIsDisplayed()

        // Switch to Profile
        bottomTab("Profile").performClick()
        composeRule.onNodeWithText("ProfileStub").assertIsDisplayed()
        bottomTab("Profile").assertIsSelected()

        // Switch back to Explore -> ViewModel instance and UI state preserved
        bottomTab("Explore").performClick()
        composeRule.onNodeWithText("ExploreStub: ui=1 vm=1").assertIsDisplayed()
        bottomTab("Explore").assertIsSelected()

        // Switch back to Journeys -> saved ViewModel instance and UI state preserved
        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("JourneysStub: ui=1 vm=1").assertIsDisplayed()
        bottomTab("Journeys").assertIsSelected()

        composeRule.runOnIdle {
            val exploreId = observedExploreIds.first()
            val journeysId = observedJourneysIds.first()
            assertNotEquals(exploreId, journeysId)
            assertEquals(setOf(exploreId), observedExploreIds.toSet())
            assertEquals(setOf(journeysId), observedJourneysIds.toSet())
            assertFalse(NavScopedCounterViewModel.clearedInstanceIds.contains(exploreId))
            assertFalse(NavScopedCounterViewModel.clearedInstanceIds.contains(journeysId))
        }
    }

    @Test
    fun reselectingActiveTab_andPoppingBackReturnsToExploreStartDestination() {
        lateinit var navController: NavHostController

        composeRule.setContent {
            HelStopTheme {
                navController = rememberNavController()
                HelStopAppShell(
                    navController = navController,
                    journeyStrip = {},
                    graphBuilder = {
                        composable<ExploreDestination> {
                            Text("ExploreStub")
                        }
                        composable<JourneyHistoryDestination> {
                            Text("JourneysStub")
                        }
                        composable<ProfileDestination> {
                            Text("ProfileStub")
                        }
                    },
                )
            }
        }

        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("JourneysStub").assertIsDisplayed()

        // Re-tap active Journeys tab: should remain on Journeys without duplicating backstack
        bottomTab("Journeys").performClick()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<JourneyHistoryDestination>() == true)
            assertTrue(navController.popBackStack())
        }

        // One back press pops directly back to Explore start destination
        composeRule.onNodeWithText("ExploreStub").assertIsDisplayed()
        bottomTab("Explore").assertIsSelected()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<ExploreDestination>() == true)
        }
    }

    @Test
    fun fullScreenDestination_hidesStripAndBottomBarAndClearsViewModelOnPop() {
        lateinit var navController: NavHostController
        val recordingVmIds = mutableListOf<Int>()

        composeRule.setContent {
            HelStopTheme {
                navController = rememberNavController()
                HelStopAppShell(
                    navController = navController,
                    journeyStrip = { tab -> Text("StripOn${tab.label}") },
                    graphBuilder = {
                        composable<ExploreDestination> {
                            Text("ExploreStub")
                        }
                        composable<JourneyHistoryDestination> {
                            Text("JourneysStub")
                        }
                        composable<ProfileDestination> {
                            Text("ProfileStub")
                        }
                        composable<FullScreenRecordingStub> {
                            FullScreenStubContent(
                                onInstanceObserved = { recordingVmIds += it },
                            )
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag(HelStopAppTestTags.BottomBar).assertIsDisplayed()
        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("StripOnJourneys").assertIsDisplayed()
        bottomTab("Explore").performClick()
        composeRule.onNodeWithText("StripOnExplore").assertIsDisplayed()

        composeRule.runOnIdle {
            navController.navigate(FullScreenRecordingStub)
        }
        composeRule.onNodeWithText("RecordingFullScreen").assertIsDisplayed()
        composeRule.onNodeWithTag(HelStopAppTestTags.BottomBar).assertDoesNotExist()
        composeRule.onNodeWithText("StripOnExplore").assertDoesNotExist()
        val firstRecordingVmId = composeRule.runOnIdle { recordingVmIds.last() }

        // Popping a non-saved full-screen destination restores the bottom bar and clears its VM
        composeRule.runOnIdle {
            navController.popBackStack()
        }
        composeRule.onNodeWithText("ExploreStub").assertIsDisplayed()
        composeRule.onNodeWithTag(HelStopAppTestTags.BottomBar).assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(NavScopedCounterViewModel.clearedInstanceIds.contains(firstRecordingVmId))
        }

        // Re-entering creates a brand-new ViewModel scoped to the new backstack entry
        composeRule.runOnIdle {
            navController.navigate(FullScreenRecordingStub)
        }
        composeRule.onNodeWithText("RecordingFullScreen").assertIsDisplayed()
        composeRule.runOnIdle {
            assertNotEquals(firstRecordingVmId, recordingVmIds.last())
        }
    }

    @Test
    fun aTallStrip_leavesTheBottomBarInPlace() {
        composeRule.setContent {
            HelStopTheme {
                HelStopAppShell(
                    navController = rememberNavController(),
                    journeyStrip = { Box(Modifier.fillMaxWidth().height(5_000.dp).testTag("strip")) },
                    graphBuilder = {
                        composable<ExploreDestination> { Text("ExploreStub") }
                        composable<JourneyHistoryDestination> {}
                        composable<ProfileDestination> {}
                    },
                )
            }
        }

        val strip = composeRule.onNodeWithTag("strip").getUnclippedBoundsInRoot()
        val bottomBar = composeRule.onNodeWithTag(HelStopAppTestTags.BottomBar).assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(bottomBar.bottom - bottomBar.top >= 68.dp)
        assertTrue(strip.bottom <= bottomBar.top + 1.dp)
    }

    private fun bottomTab(label: String) =
        composeRule.onNode(hasText(label) and isSelectable())

    @Composable
    private fun StatefulTabStub(
        label: String,
        onInstanceObserved: (Int) -> Unit,
        modifier: Modifier = Modifier,
        viewModel: NavScopedCounterViewModel = viewModel(),
    ) {
        onInstanceObserved(viewModel.instanceId)
        var uiCount by rememberSaveable { mutableIntStateOf(0) }
        val vmCount by viewModel.count.collectAsState()
        Column(modifier = modifier) {
            Text(text = "$label: ui=$uiCount vm=$vmCount")
            Button(
                onClick = {
                    uiCount += 1
                    viewModel.increment()
                },
                modifier = Modifier.testTag("increment_$label"),
            ) {
                Text(text = "Increment $label")
            }
        }
    }

    @Composable
    private fun FullScreenStubContent(
        onInstanceObserved: (Int) -> Unit,
        modifier: Modifier = Modifier,
        viewModel: NavScopedCounterViewModel = viewModel(),
    ) {
        onInstanceObserved(viewModel.instanceId)
        Text(text = "RecordingFullScreen", modifier = modifier)
    }
}
