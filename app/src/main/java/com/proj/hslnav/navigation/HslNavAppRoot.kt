package com.proj.hslnav.navigation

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
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import com.proj.hslnav.feature.explore.navigation.exploreDestination
import com.proj.hslnav.feature.journey.navigation.journeyDestinations
import com.proj.hslnav.feature.journey.navigation.journeyHistoryDestination
import com.proj.hslnav.feature.journey.navigation.navigateToJourneyDetail
import com.proj.hslnav.feature.journey.navigation.navigateToJourneyReveal
import com.proj.hslnav.feature.profile.navigation.profileDestination

@Composable
fun HslNavAppRoot(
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
    HslNavAppShell(
        navController = navController,
        ongoingJourneyPrompt = ongoingJourneyPrompt,
        onOpenOngoingJourneyPrompt = ongoingJourneyHandoff::onResultRequested,
        graphBuilder = {
            exploreDestination(
                onOpenProfile = {
                    navController.navigateToTopLevelDestination(TopLevelDestination.Profile)
                },
            )
            journeyHistoryDestination(onOpenJourney = navController::navigateToJourneyDetail)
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
internal fun HslNavAppShell(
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
    val showBottomBar = HslNavBottomBarPolicy.shouldShowBottomBar(currentDestination)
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
                modifier = Modifier.testTag(HslNavAppTestTags.OngoingJourneyPrompt),
            )
        }
        if (showBottomBar) {
            HslNavBottomBar(
                selectedTab = currentTopLevel?.tab ?: TopLevelDestination.Explore.tab,
                onSelectTab = { tab ->
                    navController.navigateToTopLevelDestination(
                        TopLevelDestination.fromTab(tab),
                    )
                },
                modifier = Modifier.testTag(HslNavAppTestTags.BottomBar),
            )
        }
    }
}

private fun tabEnterTransition(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
    EnterTransition.None
} else {
    fadeIn(animationSpec = tween(durationMillis = HslNavMotion.RoutineDurationMs))
}

private fun tabExitTransition(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
    ExitTransition.None
} else {
    fadeOut(animationSpec = tween(durationMillis = HslNavMotion.RoutineDurationMs))
}
