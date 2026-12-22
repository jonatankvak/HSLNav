package com.proj.hslnav.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTheme

internal fun NavGraphBuilder.journeysPlaceholderDestination(
    onStartJourney: () -> Unit,
) {
    composable<JourneysDestination> {
        JourneysPlaceholderScreen(
            onStartJourney = onStartJourney,
        )
    }
}

internal fun NavGraphBuilder.profilePlaceholderDestination() {
    composable<ProfileDestination> {
        ProfilePlaceholderScreen()
    }
}

@Composable
internal fun JourneysPlaceholderScreen(
    onStartJourney: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = HslNavDimens.Space20, vertical = HslNavDimens.Space20)
            .testTag(HslNavAppTestTags.JourneysPlaceholder),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
    ) {
        PlaceholderHeader(
            title = "Journeys",
            subtitle = "Your completed Helsinki transit journeys will appear here.",
        )

        HslNavSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            PlaceholderIconBadge(
                icon = HslNavIcons.Journeys,
                containerColor = colors.actionSoft,
                iconTint = colors.actionOnSoft,
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space12))
            Text(
                text = "Journey recording is up next",
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space8))
            Text(
                text = "Record live or simulated HSL Journeys to reveal Stops, Stations, " +
                    "and Territories across the HSL Service Area.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space16))
            HslNavPrimaryButton(
                text = "Start journey",
                onClick = onStartJourney,
                trailingIcon = HslNavIcons.ArrowForward,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(HslNavAppTestTags.JourneysStartButton),
            )
        }
    }
}

@Composable
internal fun ProfilePlaceholderScreen(
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = HslNavDimens.Space20, vertical = HslNavDimens.Space20)
            .testTag(HslNavAppTestTags.ProfilePlaceholder),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space16),
    ) {
        PlaceholderHeader(
            title = "Profile",
            subtitle = "Track your personal Helsinki exploration Progression.",
        )

        HslNavSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            PlaceholderIconBadge(
                icon = HslNavIcons.Profile,
                containerColor = colors.reward,
                iconTint = colors.onReward,
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space12))
            Text(
                text = "Explorer Passport coming next",
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
            Spacer(modifier = Modifier.height(HslNavDimens.Space8))
            Text(
                text = "Every accepted Journey builds your personal map of Discoveries, " +
                    "Transport Mode progress, Territories, and Achievements.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            HslNavListRow(
                title = "Discoveries & XP",
                subtitle = "Personal level, total XP, and revealed Stops",
                showBottomDivider = true,
            )
            HslNavListRow(
                title = "Transport Mode Mastery",
                subtitle = "Metro, Commuter Rail, Tram, Bus, and Ferry progress",
                showBottomDivider = true,
            )
            HslNavListRow(
                title = "Territories & Achievements",
                subtitle = "Claim Helsinki Territories and unlock milestone stamps",
            )
        }
    }
}

@Composable
private fun PlaceholderHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
    }
}

@Composable
private fun PlaceholderIconBadge(
    icon: ImageVector,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(
                width = HslNavDimens.BorderStrong,
                color = colors.borderStrong,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = iconTint,
        )
    }
}
