package com.proj.hslnav.feature.profile.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.proj.hslnav.feature.profile.ProfileRoute
import kotlinx.serialization.Serializable

/** The Profile tab. */
@Serializable
data object ProfileDestination

fun NavGraphBuilder.profileDestination() {
    composable<ProfileDestination> {
        ProfileRoute()
    }
}
