package com.helstop.app.strip

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.helstop.app.navigation.HelStopAppTestTags
import com.helstop.core.data.ongoing.OngoingJourneyStatus

/**
 * Shows the Journey Strip while there is an **Ongoing Journey**, and sends each tap to who can handle it.
 *
 * @param uiState null without an **Ongoing Journey**.
 * @param onRefreshLocation location access may have changed.
 * @param onOpenExplore shows the map, which opens the rewards by itself.
 */
@Composable
internal fun JourneyStripHost(
    uiState: JourneyStripUiState?,
    isOnExplore: Boolean,
    onAction: (JourneyStripEvent.Action) -> Unit,
    onRefreshLocation: () -> Unit,
    onAllowPreciseLocation: () -> Unit,
    onTurnOnLocation: () -> Unit,
    onOpenExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnRefreshLocation by rememberUpdatedState(onRefreshLocation)
    // Permission and location settings can change while the app is in the background.
    LifecycleResumeEffect(Unit) {
        currentOnRefreshLocation()
        onPauseOrDispose {}
    }

    // On Explore, the rewards open by themselves.
    uiState?.takeUnless { isOnExplore && it.status is OngoingJourneyStatus.RewardsReady }?.let { shown ->
        JourneyStrip(
            uiState = shown,
            isOnExplore = isOnExplore,
            onEvent = { event ->
                when (event) {
                    is JourneyStripEvent.Action -> onAction(event)
                    JourneyStripEvent.AllowPreciseLocation -> onAllowPreciseLocation()
                    JourneyStripEvent.TurnOnLocation -> onTurnOnLocation()
                    JourneyStripEvent.OpenExplore -> onOpenExplore()
                }
            },
            modifier = modifier.testTag(HelStopAppTestTags.JourneyStrip),
        )
    }
}
