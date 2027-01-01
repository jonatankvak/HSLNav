package com.helstop.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import com.helstop.feature.explore.navigation.ExploreDestination
import com.helstop.feature.explore.navigation.exploreDestination
import com.helstop.feature.journey.navigation.journeyDestinations
import com.helstop.feature.journey.navigation.journeyHistoryDestination
import com.helstop.feature.journey.navigation.navigateToJourneyDetail
import com.helstop.feature.journey.navigation.navigateToJourneyReveal
import com.helstop.feature.profile.navigation.profileDestination

@Composable
fun HelStopAppRoot(
    ongoingJourneyHandoff: OngoingJourneyHandoffViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val ongoingJourneyPrompt by ongoingJourneyHandoff.prompt.collectAsStateWithLifecycle()
    LaunchedEffect(ongoingJourneyHandoff, navController, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            ongoingJourneyHandoff.handOff(
                openReveal = navController::navigateToJourneyReveal,
                showExplore = { navController.navigateToTopLevelDestination(TopLevelDestination.Explore) },
            )
        }
    }
    HelStopAppShell(
        navController = navController,
        ongoingJourneyPrompt = ongoingJourneyPrompt,
        onOpenOngoingJourneyPrompt = ongoingJourneyHandoff::onResultRequested,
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
            profileDestination()
            journeyDestinations(
                navController = navController,
                onBackToMap = { navController.popBackStack<ExploreDestination>(inclusive = false) },
            )
        },
        modifier = modifier,
    )
}

@Composable
internal fun HelStopAppShell(
    navController: NavHostController,
    ongoingJourneyPrompt: OngoingJourneyPrompt?,
    onOpenOngoingJourneyPrompt: () -> Unit,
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

        val isOnOtherTab = currentTopLevel != null && currentTopLevel != TopLevelDestination.Explore
        if (ongoingJourneyPrompt != null && isOnOtherTab) {
            OngoingJourneyPromptBar(
                prompt = ongoingJourneyPrompt,
                onOpen = onOpenOngoingJourneyPrompt,
                modifier = Modifier.testTag(HelStopAppTestTags.OngoingJourneyPrompt),
            )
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
