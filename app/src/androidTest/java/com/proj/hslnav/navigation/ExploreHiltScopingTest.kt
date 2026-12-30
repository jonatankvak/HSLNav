package com.proj.hslnav.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.proj.hslnav.HiltTestActivity
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.feature.explore.ExploreEvent
import com.proj.hslnav.feature.explore.ExploreViewModel
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import com.proj.hslnav.feature.explore.navigation.exploreDestination
import com.proj.hslnav.feature.journey.navigation.JourneyHistoryDestination
import com.proj.hslnav.feature.profile.navigation.ProfileDestination
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ExploreHiltScopingTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun exploreViewModel_isScopedToNavBackStackEntryAndPreservedAcrossTabs() {
        var firstResolvedVm: ExploreViewModel? = null
        var latestResolvedVm: ExploreViewModel? = null

        composeRule.setContent {
            HslNavTheme {
                val navController = rememberNavController()
                HslNavAppShell(
                    navController = navController,
                    ongoingJourneyPrompt = null,
                    onOpenOngoingJourneyPrompt = {},
                    graphBuilder = {
                        composable<ExploreDestination> {
                            ExploreHiltHarness(
                                onResolved = { vm ->
                                    if (firstResolvedVm == null) {
                                        firstResolvedVm = vm
                                    }
                                    latestResolvedVm = vm
                                },
                            )
                        }
                        composable<JourneyHistoryDestination> {}
                        composable<ProfileDestination> {}
                    },
                )
            }
        }

        composeRule.onNodeWithText("ExploreHiltReady").assertIsDisplayed()

        // Verify ExploreViewModel is scoped to the NavBackStackEntry, NOT the host Activity
        val navScopedVm = checkNotNull(firstResolvedVm)
        val activityScopedVm = composeRule.runOnIdle {
            ViewModelProvider(composeRule.activity)[ExploreViewModel::class.java]
        }
        assertNotSame(activityScopedVm, navScopedVm)

        // Mutate ViewModel state, switch through Journeys -> Profile -> Explore, confirm retention
        composeRule.runOnIdle { navScopedVm.onAction(ExploreEvent.RecenterMap) }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            navScopedVm.uiState.value.recenterRequest == 1
        }
        composeRule.onNode(hasText("Journeys") and isSelectable()).performClick()
        composeRule.onNode(hasText("Profile") and isSelectable()).performClick()
        composeRule.onNode(hasText("Explore") and isSelectable()).performClick()
        composeRule.onNodeWithText("ExploreHiltReady").assertIsDisplayed()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            latestResolvedVm?.uiState?.value?.recenterRequest == 1
        }
        composeRule.runOnIdle {
            assertSame(navScopedVm, latestResolvedVm)
            assertEquals(1, latestResolvedVm?.uiState?.value?.recenterRequest)
        }
    }

    @Test
    fun exploreDestination_registersTypedRouteInNavGraph() {
        var registeredExploreNode = false

        composeRule.setContent {
            val navController = rememberNavController()
            val graph = remember(navController) {
                navController.createGraph(startDestination = ExploreDestination) {
                    exploreDestination()
                }
            }
            val startNode = graph.findNode(graph.startDestinationId)
            registeredExploreNode = startNode?.hasRoute<ExploreDestination>() == true
        }

        composeRule.runOnIdle {
            assertNotNull(composeRule.activity)
            assertTrue(registeredExploreNode)
        }
    }

    @Composable
    private fun ExploreHiltHarness(
        onResolved: (ExploreViewModel) -> Unit,
        modifier: Modifier = Modifier,
        viewModel: ExploreViewModel = hiltViewModel(),
    ) {
        onResolved(viewModel)
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        Text(text = "ExploreHiltReady", modifier = modifier)
        checkNotNull(uiState)
    }
}
