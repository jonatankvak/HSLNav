package com.proj.hslnav.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import kotlinx.serialization.Serializable
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HslNavAppNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Serializable
    private data object FullScreenRecordingStub

    @Test
    fun topLevelTabSwitching_updatesSelectionAndPreservesStateAcrossTabs() {
        composeRule.setContent {
            HslNavTheme {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                HslNavAppShell(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    graphBuilder = {
                        composable<ExploreDestination> {
                            StatefulTabStub(label = "ExploreStub")
                        }
                        composable<JourneysDestination> {
                            StatefulTabStub(label = "JourneysStub")
                        }
                        profilePlaceholderDestination()
                    },
                )
            }
        }

        // Starts on Explore with count 0; increment to 1
        composeRule.onNodeWithText("ExploreStub: 0").assertIsDisplayed()
        bottomTab("Explore").assertIsSelected()
        composeRule.onNodeWithTag("increment_ExploreStub").performClick()
        composeRule.onNodeWithText("ExploreStub: 1").assertIsDisplayed()

        // Switch to Journeys; increment to 1
        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("JourneysStub: 0").assertIsDisplayed()
        bottomTab("Journeys").assertIsSelected()
        bottomTab("Explore").assertIsNotSelected()
        composeRule.onNodeWithTag("increment_JourneysStub").performClick()
        composeRule.onNodeWithText("JourneysStub: 1").assertIsDisplayed()

        // Switch to Profile placeholder
        bottomTab("Profile").performClick()
        composeRule.onNodeWithTag(HslNavAppTestTags.ProfilePlaceholder).assertIsDisplayed()
        bottomTab("Profile").assertIsSelected()

        // Switch back to Explore -> saved state preserved
        bottomTab("Explore").performClick()
        composeRule.onNodeWithText("ExploreStub: 1").assertIsDisplayed()
        bottomTab("Explore").assertIsSelected()

        // Switch back to Journeys -> saved state preserved
        bottomTab("Journeys").performClick()
        composeRule.onNodeWithText("JourneysStub: 1").assertIsDisplayed()
        bottomTab("Journeys").assertIsSelected()
    }

    @Test
    fun reselectingActiveTab_andPoppingBackReturnsToExploreStartDestination() {
        lateinit var navController: NavHostController

        composeRule.setContent {
            HslNavTheme {
                navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                HslNavAppShell(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    graphBuilder = {
                        composable<ExploreDestination> {
                            Text("ExploreStub")
                        }
                        journeysPlaceholderDestination(onStartJourney = {})
                        profilePlaceholderDestination()
                    },
                )
            }
        }

        bottomTab("Journeys").performClick()
        composeRule.onNodeWithTag(HslNavAppTestTags.JourneysPlaceholder).assertIsDisplayed()

        // Re-tap active Journeys tab: should remain on Journeys without duplicating backstack
        bottomTab("Journeys").performClick()
        composeRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<JourneysDestination>() == true)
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
    fun fullScreenDestination_hidesBottomBarAndRestoresItOnBack() {
        lateinit var navController: NavHostController

        composeRule.setContent {
            HslNavTheme {
                navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                HslNavAppShell(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    graphBuilder = {
                        composable<ExploreDestination> {
                            Text("ExploreStub")
                        }
                        journeysPlaceholderDestination(onStartJourney = {})
                        profilePlaceholderDestination()
                        composable<FullScreenRecordingStub> {
                            Text("RecordingFullScreen")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag(HslNavAppTestTags.BottomBar).assertIsDisplayed()

        composeRule.runOnIdle {
            navController.navigate(FullScreenRecordingStub)
        }
        composeRule.onNodeWithText("RecordingFullScreen").assertIsDisplayed()
        composeRule.onNodeWithTag(HslNavAppTestTags.BottomBar).assertDoesNotExist()

        composeRule.runOnIdle {
            navController.popBackStack()
        }
        composeRule.onNodeWithText("ExploreStub").assertIsDisplayed()
        composeRule.onNodeWithTag(HslNavAppTestTags.BottomBar).assertIsDisplayed()
    }

    @Test
    fun journeysPlaceholder_startJourneyButtonTriggersHook() {
        var started = false

        composeRule.setContent {
            HslNavTheme {
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                HslNavAppShell(
                    navController = navController,
                    snackbarHostState = snackbarHostState,
                    graphBuilder = {
                        composable<ExploreDestination> {
                            Text("ExploreStub")
                        }
                        journeysPlaceholderDestination(onStartJourney = { started = true })
                        profilePlaceholderDestination()
                    },
                )
            }
        }

        bottomTab("Journeys").performClick()
        composeRule.onNodeWithTag(HslNavAppTestTags.JourneysStartButton)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertTrue(started)
    }

    private fun bottomTab(label: String) =
        composeRule.onNode(hasText(label) and isSelectable())

    @Composable
    private fun StatefulTabStub(
        label: String,
        modifier: Modifier = Modifier,
    ) {
        var count by rememberSaveable { mutableIntStateOf(0) }
        Column(modifier = modifier) {
            Text(text = "$label: $count")
            Button(
                onClick = { count += 1 },
                modifier = Modifier.testTag("increment_$label"),
            ) {
                Text(text = "Increment $label")
            }
        }
    }
}
