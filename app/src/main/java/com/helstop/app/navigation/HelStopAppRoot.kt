package com.helstop.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.helstop.app.strip.JourneyStripHost
import com.helstop.app.strip.JourneyStripViewModel
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import com.helstop.feature.explore.navigation.ExploreDestination
import com.helstop.feature.explore.navigation.exploreDestination
import com.helstop.feature.explore.rememberJourneyLocationAccess
import com.helstop.feature.journey.navigation.journeyDestinations
import com.helstop.feature.journey.navigation.journeyHistoryDestination
import com.helstop.feature.journey.navigation.navigateToJourneyDetail
import com.helstop.feature.journey.navigation.navigateToJourneyReveal
import com.helstop.feature.profile.navigation.profileDestinations
import kotlinx.coroutines.flow.map

@Composable
fun HelStopAppRoot(
    ongoingJourneyHandoff: OngoingJourneyHandoffViewModel,
    journeyStrip: JourneyStripViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(ongoingJourneyHandoff, navController, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            ongoingJourneyHandoff.handOff(
                isExploreShown = navController.currentBackStackEntryFlow
                    .map { it.destination.hasRoute<ExploreDestination>() },
                openReveal = navController::navigateToJourneyReveal,
                showExplore = { navController.navigateToTopLevelDestination(TopLevelDestination.Explore) },
            )
        }
    }
    // Out here, because it remembers what it asked while a full screen hides the strip.
    val locationAccess = rememberJourneyLocationAccess(onAccessChange = journeyStrip::onRefreshLocation)
    HelStopAppShell(
        navController = navController,
        journeyStrip = { tab ->
            val stripUiState by journeyStrip.uiState.collectAsStateWithLifecycle()
            JourneyStripHost(
                uiState = stripUiState,
                isOnExplore = tab == TopLevelDestination.Explore,
                onAction = journeyStrip::onAction,
                onRefreshLocation = journeyStrip::onRefreshLocation,
                onAllowPreciseLocation = locationAccess.allowPrecise,
                onTurnOnLocation = locationAccess.turnOn,
                onOpenExplore = ongoingJourneyHandoff::onResultRequested,
            )
        },
        graphBuilder = {
            exploreDestination(
                onOpenProfile = {
                    navController.navigateToTopLevelDestination(TopLevelDestination.Profile)
                },
            )
            journeyHistoryDestination(
                onOpenJourney = navController::navigateToJourneyDetail,
                onGoToExplore = {
                    navController.navigateToTopLevelDestination(TopLevelDestination.Explore)
                },
            )
            profileDestinations(
                navController = navController,
                onGoToExplore = { navController.navigateToTopLevelDestination(TopLevelDestination.Explore) },
            )
            journeyDestinations(
                navController = navController,
                onBackToMap = { navController.popBackStack<ExploreDestination>(inclusive = false) },
            )
        },
        modifier = modifier,
    )
}

/** @param journeyStrip shown above the bottom bar on every tab. */
@Composable
internal fun HelStopAppShell(
    navController: NavHostController,
    journeyStrip: @Composable (TopLevelDestination) -> Unit,
    graphBuilder: NavGraphBuilder.() -> Unit,
    modifier: Modifier = Modifier,
    startDestination: Any = ExploreDestination,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentTopLevel = TopLevelDestination.fromDestination(currentDestination)
    // There is no destination yet on the first frame, and the app starts on a tab.
    val showBottomBar = currentDestination == null || currentTopLevel != null
    val reducedMotion = rememberReducedMotionEnabled()

    Column(modifier = modifier.fillMaxSize()) {
        // The bottom bar gets its height first, and a strip with large text only what is left.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                enterTransition = { tabEnterTransition(reducedMotion) },
                exitTransition = { tabExitTransition(reducedMotion) },
                popEnterTransition = { tabEnterTransition(reducedMotion) },
                popExitTransition = { tabExitTransition(reducedMotion) },
                builder = graphBuilder,
            )
            if (currentTopLevel != null) {
                Box(modifier = Modifier.stayBelowStatusBar()) { journeyStrip(currentTopLevel) }
            }
        }
        if (showBottomBar) {
            HelStopBottomBar(
                selectedTab = currentTopLevel ?: TopLevelDestination.Explore,
                onSelectTab = navController::navigateToTopLevelDestination,
                modifier = Modifier.testTag(HelStopAppTestTags.BottomBar),
            )
        }
    }
}

@Composable
private fun Modifier.stayBelowStatusBar(): Modifier {
    val statusBars = WindowInsets.statusBars
    return layout { measurable, constraints ->
        val maxHeight = (constraints.maxHeight - statusBars.getTop(this)).coerceAtLeast(0)
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxHeight))
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
}

private fun tabEnterTransition(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
    EnterTransition.None
} else {
    fadeIn(animationSpec = tween(durationMillis = HelStopMotion.RoutineDurationMs))
}

private fun tabExitTransition(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
    ExitTransition.None
} else {
    fadeOut(animationSpec = tween(durationMillis = HelStopMotion.RoutineDurationMs))
}
