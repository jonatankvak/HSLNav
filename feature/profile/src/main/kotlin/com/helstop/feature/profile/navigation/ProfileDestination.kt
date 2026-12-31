package com.helstop.feature.profile.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.helstop.feature.profile.ProfileRoute
import kotlinx.serialization.Serializable

/** The Profile tab. */
@Serializable
data object ProfileDestination

fun NavGraphBuilder.profileDestination() {
    composable<ProfileDestination> {
        ProfileRoute()
    }
}
