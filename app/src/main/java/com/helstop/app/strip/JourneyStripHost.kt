package com.helstop.app.strip

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.helstop.app.navigation.HelStopAppTestTags
import com.helstop.core.data.ongoing.OngoingJourneyStatus
import com.helstop.feature.explore.rememberJourneyLocationAccess

/**
 * Connects the Journey Strip to the system dialogs and the Settings app.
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
    onOpenExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnRefreshLocation by rememberUpdatedState(onRefreshLocation)
    val locationAccess = rememberJourneyLocationAccess(onAccessChange = onRefreshLocation)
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
                    JourneyStripEvent.AllowPreciseLocation -> locationAccess.allowPrecise()
                    JourneyStripEvent.TurnOnLocation -> locationAccess.turnOn()
                    JourneyStripEvent.OpenExplore -> onOpenExplore()
                }
            },
            modifier = modifier.testTag(HelStopAppTestTags.JourneyStrip),
        )
    }
}
