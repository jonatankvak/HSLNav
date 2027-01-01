package com.helstop.feature.profile.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.helstop.feature.profile.DataCreditsRoute
import com.helstop.feature.profile.ProfileRoute
import com.helstop.feature.profile.ProfileViewModel
import com.helstop.feature.profile.diagnostics.DiagnosticsQuestionRoute
import com.helstop.feature.profile.diagnostics.DiagnosticsViewModel
import com.helstop.feature.profile.diagnostics.ReportDetailsRoute
import kotlinx.serialization.Serializable

/** The Profile tab. */
@Serializable
data object ProfileDestination

/** What the crash and problem reports contain. */
@Serializable
internal data object ReportDetailsDestination

/** The question that comes before reports are turned on. */
@Serializable
internal data object DiagnosticsQuestionDestination

@Serializable
internal data object DataCreditsDestination

/** Registers the Profile tab and the full screens that it opens. */
fun NavGraphBuilder.profileDestinations(navController: NavController, onGoToExplore: () -> Unit) {
    profileDestinations(
        navController = navController,
        onGoToExplore = onGoToExplore,
        profileViewModel = { owner -> hiltViewModel(owner) },
        diagnosticsViewModel = { owner -> hiltViewModel(owner) },
    )
}

/**
 * Every screen uses the ViewModels of the Profile tab, so that an answer that could not be saved is
 * still known there after the question closes. Pops name their destination so that a double tap cannot
 * leave more than one screen.
 */
internal fun NavGraphBuilder.profileDestinations(
    navController: NavController,
    onGoToExplore: () -> Unit,
    profileViewModel: @Composable (ViewModelStoreOwner) -> ProfileViewModel,
    diagnosticsViewModel: @Composable (ViewModelStoreOwner) -> DiagnosticsViewModel,
) {
    composable<ProfileDestination> { entry ->
        ProfileRoute(
            viewModel = profileViewModel(entry),
            diagnosticsViewModel = diagnosticsViewModel(entry),
            onAskAboutReports = { navController.open(DiagnosticsQuestionDestination) },
            onOpenReportDetails = { navController.open(ReportDetailsDestination) },
            onOpenDataCredits = { navController.open(DataCreditsDestination) },
            onGoToExplore = onGoToExplore,
        )
    }
    composable<ReportDetailsDestination> { entry ->
        ReportDetailsRoute(
            viewModel = diagnosticsViewModel(navController.rememberProfileEntry(entry)),
            onAsk = { navController.open(DiagnosticsQuestionDestination) },
            onBack = { navController.popBackStack<ReportDetailsDestination>(inclusive = true) },
        )
    }
    composable<DiagnosticsQuestionDestination> { entry ->
        DiagnosticsQuestionRoute(
            viewModel = diagnosticsViewModel(navController.rememberProfileEntry(entry)),
            onClose = { navController.popBackStack<DiagnosticsQuestionDestination>(inclusive = true) },
        )
    }
    composable<DataCreditsDestination> { entry ->
        DataCreditsRoute(
            viewModel = profileViewModel(navController.rememberProfileEntry(entry)),
            onBack = { navController.popBackStack<DataCreditsDestination>(inclusive = true) },
        )
    }
}

private fun NavController.open(destination: Any) = navigate(destination) { launchSingleTop = true }

/** The screens above are only opened from Profile, so it is always below them. */
@Composable
private fun NavController.rememberProfileEntry(entry: NavBackStackEntry): NavBackStackEntry =
    remember(this, entry) { getBackStackEntry<ProfileDestination>() }
