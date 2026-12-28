package com.proj.hslnav.feature.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.SimulatedJourney

@Composable
internal fun StartJourneyRoute(
    onClose: () -> Unit,
    onStartSimulatedJourney: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StartJourneyViewModel = hiltViewModel(),
) {
    val simulatedJourneys by viewModel.simulatedJourneys.collectAsStateWithLifecycle()
    StartJourneyScreen(
        simulatedJourneys = simulatedJourneys,
        onClose = onClose,
        onStartSimulatedJourney = onStartSimulatedJourney,
        modifier = modifier,
    )
}

@Composable
internal fun StartJourneyScreen(
    simulatedJourneys: List<SimulatedJourney>,
    onClose: () -> Unit,
    onStartSimulatedJourney: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    JourneyScreenLayout(modifier = modifier) {
        Row(verticalAlignment = Alignment.Top) {
            JourneyScreenHeader(
                title = "Simulated journeys",
                subtitle = "Pick a simulated journey. It plays back in about 12 seconds.",
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = HslNavIcons.Close,
                    contentDescription = "Close",
                    tint = HslNavTheme.colors.inkPrimary,
                )
            }
        }
        simulatedJourneys.forEach { journey ->
            SimulatedJourneyCard(
                journey = journey,
                onClick = { onStartSimulatedJourney(journey.id) },
            )
        }
        LiveJourneyHintCard()
    }
}

@Composable
private fun SimulatedJourneyCard(
    journey: SimulatedJourney,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HslNavSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        floatingOverMap = true,
        onClick = onClick,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(HslNavDimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransitModePill(mode = journey.mode)
            HslNavTabularText(
                text = "${journey.stops.size} stops",
                style = MaterialTheme.typography.labelMedium,
                color = HslNavTheme.colors.inkSecondary,
            )
        }
        Spacer(modifier = Modifier.height(HslNavDimens.Space8))
        Text(
            text = journey.title,
            style = MaterialTheme.typography.titleMedium,
            color = HslNavTheme.colors.inkPrimary,
        )
        Text(
            text = journey.description,
            style = MaterialTheme.typography.bodySmall,
            color = HslNavTheme.colors.inkSecondary,
        )
    }
}

@Composable
private fun LiveJourneyHintCard(modifier: Modifier = Modifier) {
    HslNavSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = HslNavTheme.colors.surfaceSubtle,
        borderColor = HslNavTheme.colors.hairline,
    ) {
        Text(
            text = "Real transit journeys start on Explore",
            style = MaterialTheme.typography.titleMedium,
            color = HslNavTheme.colors.inkPrimary,
        )
        Text(
            text = "Tap Start journey on the Explore map to record a live HSL journey.",
            style = MaterialTheme.typography.bodySmall,
            color = HslNavTheme.colors.inkSecondary,
        )
    }
}
