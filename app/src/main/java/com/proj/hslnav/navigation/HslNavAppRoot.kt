package com.proj.hslnav.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.proj.hslnav.core.designsystem.HslNavBottomBar
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import com.proj.hslnav.feature.explore.navigation.exploreDestination
import kotlinx.coroutines.launch

@Composable
fun HslNavAppRoot(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val onStartJourney: () -> Unit = {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = "Journey recording is coming in the next milestone.",
                duration = SnackbarDuration.Short,
            )
        }
    }

    HslNavAppShell(
        navController = navController,
        snackbarHostState = snackbarHostState,
        graphBuilder = {
            exploreDestination(onStartJourney = onStartJourney)
            journeysPlaceholderDestination(onStartJourney = onStartJourney)
            profilePlaceholderDestination()
        },
        modifier = modifier,
    )
}

@Composable
internal fun HslNavAppShell(
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { tabEnterTransition(reducedMotion) },
                exitTransition = { tabExitTransition(reducedMotion) },
                popEnterTransition = { tabEnterTransition(reducedMotion) },
                popExitTransition = { tabExitTransition(reducedMotion) },
                builder = graphBuilder,
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(
                        top = HslNavDimens.Space16,
                        start = HslNavDimens.Space16,
                        end = HslNavDimens.Space16,
                    ),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = HslNavTheme.colors.inkPrimary,
                    contentColor = HslNavTheme.colors.surface,
                )
            }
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
