package com.proj.hslnav.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.TransitMode

/** Explains why there are no nearby stops to list, with a way out when there is one. */
@Composable
internal fun NearbyStatus(
    nearbyTransitState: NearbyTransitUiState,
    selectedMode: TransitMode?,
    onRetry: () -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (nearbyTransitState) {
        NearbyTransitUiState.Loading -> LoadingStatus(
            modifier = modifier.testTag(ExploreTestTags.LoadingStatus),
        )

        is NearbyTransitUiState.Error -> StatusMessage(
            title = nearbyTransitState.reason.title(),
            message = nearbyTransitState.message(),
            actionLabel = if (nearbyTransitState.retryable) "Retry" else null,
            onAction = onRetry,
            actionTag = ExploreTestTags.RetryButton,
            modifier = modifier.testTag(ExploreTestTags.ErrorStatus),
        )

        NearbyTransitUiState.Empty -> StatusMessage(
            title = "No nearby stops found",
            message = "Try refreshing to check for HSL stops in this area.",
            actionLabel = "Retry",
            onAction = onRetry,
            actionTag = ExploreTestTags.RetryButton,
            modifier = modifier.testTag(ExploreTestTags.EmptyStatus),
        )

        is NearbyTransitUiState.Content -> StatusMessage(
            title = "No ${selectedMode?.displayLabel()?.lowercase() ?: "selected"} stops nearby",
            message = "Switch back to all modes to view nearby stops.",
            actionLabel = "Show all",
            onAction = onClearFilter,
            actionTag = ExploreTestTags.ClearFilterButton,
            modifier = modifier.testTag(ExploreTestTags.FilteredEmptyStatus),
        )
    }
}

@Composable
private fun LoadingStatus(modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HslNavDimens.MinTouchTarget)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = colors.action,
        )
        Text(
            text = "Loading nearby stops…",
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
        )
    }
}

@Composable
private fun StatusMessage(
    title: String,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit,
    actionTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        // Top-aligned so large text cannot push the action below the sheet's peek height.
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkPrimary,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
        }
        if (actionLabel != null) {
            HslNavSecondaryButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.testTag(actionTag),
            )
        }
    }
}

private fun NearbyTransitUiError.title(): String = when (this) {
    NearbyTransitUiError.CONNECTION -> "Unable to load stops"
    NearbyTransitUiError.RATE_LIMITED -> "Too many requests"
    NearbyTransitUiError.CONFIGURATION -> "Transit data unavailable"
    NearbyTransitUiError.INVALID_REQUEST -> "Invalid area query"
    NearbyTransitUiError.INVALID_RESPONSE -> "Unexpected transit data"
    NearbyTransitUiError.UNKNOWN -> "Could not load stops"
}

private fun NearbyTransitUiState.Error.message(): String = when (reason) {
    NearbyTransitUiError.CONNECTION -> "Check your internet connection and try again."
    NearbyTransitUiError.RATE_LIMITED -> if (retryAfterSeconds != null) {
        "Digitransit rate limit reached. Try again in ${retryAfterSeconds}s."
    } else {
        "Digitransit rate limit reached. Please try again shortly."
    }
    NearbyTransitUiError.CONFIGURATION -> "Digitransit API key is missing or not authorized."
    NearbyTransitUiError.INVALID_REQUEST -> "Unable to query stops for this location."
    NearbyTransitUiError.INVALID_RESPONSE -> "The transit service returned an unreadable response."
    NearbyTransitUiError.UNKNOWN -> "Something went wrong while fetching nearby stops."
}
