package com.proj.hslnav.feature.journey.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.proj.hslnav.feature.journey.JourneyDetailRoute
import com.proj.hslnav.feature.journey.JourneyHistoryRoute
import com.proj.hslnav.feature.journey.JourneyRevealRoute
import kotlinx.serialization.Serializable

/** The Journeys tab. */
@Serializable
data object JourneyHistoryDestination

/** One accepted **Journey**, opened from the Journeys tab. */
@Serializable
internal data class JourneyDetailDestination(val journeyId: String)

@Serializable
internal data class JourneyRevealDestination(
    val journeyId: String,
    val droppedRideNotes: List<String> = emptyList(),
)

fun NavController.navigateToJourneyDetail(journeyId: String) {
    navigate(JourneyDetailDestination(journeyId)) { launchSingleTop = true }
}

/** Opens the Reward Reveal directly for an accepted live **Journey**. */
fun NavController.navigateToJourneyReveal(
    journeyId: String,
    droppedRideNotes: List<String> = emptyList(),
) {
    navigate(JourneyRevealDestination(journeyId = journeyId, droppedRideNotes = droppedRideNotes)) {
        launchSingleTop = true
    }
}

fun NavGraphBuilder.journeyHistoryDestination(onOpenJourney: (String) -> Unit) {
    composable<JourneyHistoryDestination> {
        JourneyHistoryRoute(onOpenJourney = onOpenJourney)
    }
}

/**
 * Registers Journey detail and the Reward Reveal. Pops name their destination so that a double tap cannot leave more
 * than one screen.
 */
fun NavGraphBuilder.journeyDestinations(
    navController: NavController,
    onBackToMap: () -> Unit,
) {
    composable<JourneyDetailDestination> { entry ->
        JourneyDetailRoute(
            journeyId = entry.toRoute<JourneyDetailDestination>().journeyId,
            onClose = { navController.popBackStack<JourneyDetailDestination>(inclusive = true) },
        )
    }
    composable<JourneyRevealDestination> { entry ->
        val destination = entry.toRoute<JourneyRevealDestination>()
        JourneyRevealRoute(
            journeyId = destination.journeyId,
            droppedRideNotes = destination.droppedRideNotes,
            onBackToMap = onBackToMap,
        )
    }
}
