package com.proj.hslnav.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.proj.hslnav.core.designsystem.HslNavBottomTab
import com.proj.hslnav.feature.explore.navigation.ExploreDestination
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

/**
 * Type-safe top-level route for the Journeys tab until `:feature:journey` (JON-10) owns it.
 */
@Serializable
data object JourneysDestination

/**
 * Type-safe top-level route for the Profile tab until `:feature:profile` (JON-11) owns it.
 */
@Serializable
data object ProfileDestination

/**
 * Top-level bottom-bar destinations in `:app`, mapping each [HslNavBottomTab] to its type-safe
 * Kotlin Serialization route.
 */
enum class TopLevelDestination(
    val tab: HslNavBottomTab,
    val route: Any,
    val routeClass: KClass<*>,
    val showsBottomBar: Boolean = true,
) {
    Explore(
        tab = HslNavBottomTab.Explore,
        route = ExploreDestination,
        routeClass = ExploreDestination::class,
    ),
    Journeys(
        tab = HslNavBottomTab.Journeys,
        route = JourneysDestination,
        routeClass = JourneysDestination::class,
    ),
    Profile(
        tab = HslNavBottomTab.Profile,
        route = ProfileDestination,
        routeClass = ProfileDestination::class,
    ),
    ;

    companion object {
        fun fromTab(tab: HslNavBottomTab): TopLevelDestination = when (tab) {
            HslNavBottomTab.Explore -> Explore
            HslNavBottomTab.Journeys -> Journeys
            HslNavBottomTab.Profile -> Profile
        }

        internal fun fromRouteClass(routeClass: KClass<*>): TopLevelDestination? =
            entries.firstOrNull { it.routeClass == routeClass }

        fun fromDestination(destination: NavDestination?): TopLevelDestination? =
            entries.firstOrNull { entry ->
                destination?.hasRoute(entry.routeClass) == true
            }
    }
}

/**
 * Determines whether the persistent [com.proj.hslnav.core.designsystem.HslNavBottomBar] should be
 * visible for a given [NavDestination].
 *
 * Only registered top-level tab destinations display the bottom bar; full-screen non-tab flows
 * (such as upcoming Journey Recording -> Review -> Reveal screens) automatically hide it.
 */
object HslNavBottomBarPolicy {
    fun shouldShowBottomBar(destination: NavDestination?): Boolean =
        destination == null || shouldShowBottomBar(TopLevelDestination.fromDestination(destination))

    internal fun shouldShowBottomBarForRoute(routeClass: KClass<*>?): Boolean =
        routeClass == null || shouldShowBottomBar(TopLevelDestination.fromRouteClass(routeClass))

    private fun shouldShowBottomBar(topLevel: TopLevelDestination?): Boolean =
        topLevel?.showsBottomBar == true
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
    const val JourneysPlaceholder = "hslnav_journeys_placeholder"
    const val ProfilePlaceholder = "hslnav_profile_placeholder"
    const val JourneysStartButton = "hslnav_journeys_start_button"
}
