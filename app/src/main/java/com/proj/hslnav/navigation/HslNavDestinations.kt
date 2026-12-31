package com.proj.hslnav.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import com.proj.hslnav.feature.journey.navigation.JourneyHistoryDestination
import com.proj.hslnav.feature.profile.navigation.ProfileDestination
import kotlin.reflect.KClass

/**
 * The tabs of [HslNavBottomBar], each with its label, icon, and type-safe Kotlin Serialization
 * route. Destinations that are not listed here are full-screen and hide the bottom bar.
 */
enum class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val routeClass: KClass<*>,
) {
    Explore(
        label = "Explore",
        icon = HslNavIcons.Explore,
        route = ExploreDestination,
        routeClass = ExploreDestination::class,
    ),
    Journeys(
        label = "Journeys",
        icon = HslNavIcons.Journeys,
        route = JourneyHistoryDestination,
        routeClass = JourneyHistoryDestination::class,
    ),
    Profile(
        label = "Profile",
        icon = HslNavIcons.Profile,
        route = ProfileDestination,
        routeClass = ProfileDestination::class,
    ),
    ;

    companion object {
        fun fromDestination(destination: NavDestination?): TopLevelDestination? =
            entries.firstOrNull { entry ->
                destination?.hasRoute(entry.routeClass) == true
            }
    }
}

/**
 * Navigates between top-level tabs while preserving each tab's backstack and ViewModel/UI state.
 */
fun NavController.navigateToTopLevelDestination(destination: TopLevelDestination) {
    if (currentDestination?.hasRoute(destination.routeClass) == true) {
        return
    }
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

object HslNavAppTestTags {
    const val BottomBar = "hslnav_bottom_bar"
    const val OngoingJourneyPrompt = "hslnav_ongoing_journey_prompt"
}
