package com.proj.hslnav.feature.explore.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.proj.hslnav.feature.explore.ExploreRoute
import kotlinx.serialization.Serializable

/**
 * Type-safe top-level route for the Explore discovery map destination.
 */
@Serializable
data object ExploreDestination

/**
 * Registers the Explore destination in the host [NavGraphBuilder] so `:app` wires routes without
 * coupling feature modules to each other.
 */
fun NavGraphBuilder.exploreDestination(
    onOpenReveal: (journeyId: String, droppedRideNotes: List<String>) -> Unit,
    onOpenProfile: () -> Unit = {},
) {
    composable<ExploreDestination> {
        ExploreRoute(
            onOpenReveal = onOpenReveal,
            onOpenProfile = onOpenProfile,
        )
    }
}
