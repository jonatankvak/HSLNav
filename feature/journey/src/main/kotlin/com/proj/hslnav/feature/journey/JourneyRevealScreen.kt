package com.proj.hslnav.feature.journey

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.proj.hslnav.core.designsystem.HslNavChallengeCard
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
import com.proj.hslnav.core.designsystem.HslNavSecondaryButton
import com.proj.hslnav.core.designsystem.HslNavSurfaceCard
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.designsystem.rememberReducedMotionEnabled
import com.proj.hslnav.core.model.Journey
import com.proj.hslnav.core.model.JourneyRewardSummary
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.dominantTransitMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** When each part of the reveal starts (`DESIGN.md` §6.1). */
private enum class RevealBeat(val startMillis: Long) {
    Path(0),
    Stops(450),
    Territories(900),
    Xp(1_200),
    Achievements(1_700),
    Challenge(2_200),
}

private const val LastBeatMillis = 600L

@Composable
internal fun JourneyRevealRoute(
    journeyId: String,
    droppedRideNotes: List<String>,
    onBackToMap: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyRevealViewModel = hiltViewModel<JourneyRevealViewModel, JourneyRevealViewModel.Factory> {
        it.create(journeyId, droppedRideNotes)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    when (val state = uiState) {
        JourneyRevealUiState.Loading -> JourneyScreenLayout(modifier = modifier) {
            JourneyScreenHeader(title = "Journey saved", subtitle = "Working out your rewards…")
        }
        JourneyRevealUiState.Error -> JourneyScreenLayout(
            modifier = modifier,
            footer = { BackToMapButton(onBackToMap) },
        ) {
            JourneyScreenHeader(
                title = "Rewards unavailable",
                subtitle = "We could not show the rewards for this journey. Your progress is on the map.",
            )
        }
        is JourneyRevealUiState.Content -> JourneyRevealScreen(
            journey = state.journey,
            rewards = state.rewards,
            onBackToMap = onBackToMap,
            modifier = modifier,
            droppedRideNotes = state.droppedRideNotes,
        )
    }
}

@Composable
internal fun JourneyRevealScreen(
    journey: Journey,
    rewards: JourneyRewardSummary,
    onBackToMap: () -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = rememberReducedMotionEnabled(),
    droppedRideNotes: List<String> = emptyList(),
) {
    val haptic = LocalHapticFeedback.current
    var beat by remember(journey.id) { mutableStateOf(RevealBeat.Path) }
    // Set by a tap, by the last beat, or right away with reduced motion. Saved so that rotating the
    // device does not replay the reveal.
    var isFinished by rememberSaveable(journey.id) { mutableStateOf(reducedMotion) }
    val newLocationIds = remember(rewards.newlyDiscoveredLocations) {
        rewards.newlyDiscoveredLocations.mapTo(mutableSetOf(), TransitLocation::id)
    }

    LaunchedEffect(journey.id, isFinished) {
        if (isFinished) return@LaunchedEffect
        playBeats(rewards, haptic) { beat = it }
        isFinished = true
    }

    fun isRevealed(revealBeat: RevealBeat) = isFinished || beat >= revealBeat

    JourneyScreenLayout(
        modifier = modifier.pointerInput(journey.id) { detectTapGestures { isFinished = true } },
        headerContainerColor = HslNavTheme.colors.rewardSoft,
        header = {
            JourneyScreenHeader(title = "Journey complete!", subtitle = journey.title)
        },
        footer = {
            if (!isFinished) {
                HslNavSecondaryButton(
                    text = "Skip animation",
                    onClick = { isFinished = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BackToMapButton(onBackToMap)
        },
    ) {
        // A new key drops unfinished animations, so everything is in its final state after a skip.
        key(isFinished) {
            RevealMap(
                journey = journey,
                newLocationIds = newLocationIds,
                areStopsRevealed = isRevealed(RevealBeat.Stops),
                isFinished = isFinished,
            )
            RevealSection(isRevealed(RevealBeat.Stops), isFinished) {
                Discoveries(rewards.newlyDiscoveredLocations)
            }
            if (rewards.updatedTerritories.isNotEmpty()) {
                RevealSection(isRevealed(RevealBeat.Territories), isFinished) {
                    Territories(rewards.updatedTerritories)
                }
            }
            RevealSection(isRevealed(RevealBeat.Xp), isFinished) {
                XpEarned(rewards, isRevealed(RevealBeat.Xp))
            }
            if (rewards.newlyUnlockedAchievements.isNotEmpty() || rewards.completedChallenges.isNotEmpty()) {
                RevealSection(
                    isRevealed = isRevealed(RevealBeat.Achievements),
                    isFinished = isFinished,
                    initialScale = 1.6f,
                    animationSpec = spring(dampingRatio = 0.45f),
                ) {
                    Unlocks(rewards.newlyUnlockedAchievements, rewards.completedChallenges)
                    if (rewards.newlyUnlockedAchievements.isNotEmpty() &&
                        beat >= RevealBeat.Achievements &&
                        !isFinished
                    ) {
                        ConfettiBurst(Modifier.matchParentSize())
                    }
                }
            }
            rewards.nextSuggestedChallenge?.let { challenge ->
                RevealSection(isRevealed(RevealBeat.Challenge), isFinished) {
                    HslNavChallengeCard(
                        eyebrow = "Next challenge",
                        title = challenge.title,
                        subtitle = "${challenge.currentCount} / ${challenge.targetCount} · ${challenge.description}",
                        xpRewardLabel = "+${challenge.xpReward} XP",
                    )
                }
            }
            if (droppedRideNotes.isNotEmpty()) {
                RevealSection(isRevealed(RevealBeat.Challenge), isFinished) {
                    DroppedRidesNotice(notes = droppedRideNotes)
                }
            }
        }
    }
}

@Composable
private fun DroppedRidesNotice(
    notes: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    HslNavSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = colors.surfaceSubtle,
        borderColor = colors.hairline,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space8)) {
            Text(
                text = "Not everything counted",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
            )
            notes.forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

private suspend fun playBeats(
    rewards: JourneyRewardSummary,
    haptic: HapticFeedback,
    onBeat: (RevealBeat) -> Unit,
) {
    RevealBeat.entries.zipWithNext { current, next ->
        delay(next.startMillis - current.startMillis)
        onBeat(next)
        if (next == RevealBeat.Stops && rewards.newlyDiscoveredLocations.isNotEmpty()) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        val isCelebration = rewards.newlyUnlockedAchievements.isNotEmpty() || rewards.leveledUp
        if (next == RevealBeat.Achievements && isCelebration) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    delay(LastBeatMillis)
}

@Composable
private fun BackToMapButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    HslNavPrimaryButton(text = "Back to map", onClick = onClick, modifier = modifier.fillMaxWidth())
}

/**
 * Fades and scales [content] in, and scrolls to it while the reveal is playing. The space is
 * reserved from the start so nothing jumps.
 */
@Composable
private fun RevealSection(
    isRevealed: Boolean,
    isFinished: Boolean,
    modifier: Modifier = Modifier,
    initialScale: Float = 0.9f,
    animationSpec: FiniteAnimationSpec<Float> = HslNavMotion.snappyTransitionSpring(),
    content: @Composable BoxScope.() -> Unit,
) {
    val animatedState = animateFloatAsState(if (isRevealed) 1f else 0f, animationSpec, label = "RevealSection")
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(isRevealed, isFinished) {
        if (isRevealed && !isFinished) bringIntoViewRequester.bringIntoView()
    }
    Box(
        modifier = modifier
            .bringIntoViewRequester(bringIntoViewRequester)
            .fillMaxWidth()
            .graphicsLayer {
                val animated = animatedState.value
                val scale = initialScale + (1f - initialScale) * animated
                alpha = animated.coerceIn(0f, 1f)
                scaleX = scale
                scaleY = scale
            },
        content = content,
    )
}

@Composable
private fun RevealMap(
    journey: Journey,
    newLocationIds: Set<String>,
    areStopsRevealed: Boolean,
    isFinished: Boolean,
    modifier: Modifier = Modifier,
) {
    val initialProgress = if (isFinished) 1f else 0f
    val pathFraction = remember(journey.id) { Animatable(initialProgress) }
    val stopScales = remember(journey.id) { journey.visitedStops.map { Animatable(initialProgress) } }
    val pathPositions = remember(journey.id, journey.path) { journey.path.map { it.position } }
    val mapStops = remember(journey.id, journey.visitedStops, newLocationIds) {
        journey.visitedStops.map { stop ->
            JourneyMapStop(
                position = stop.stopPosition,
                mode = stop.modes.dominantTransitMode(),
                isNewDiscovery = stop.transitLocationId in newLocationIds,
            )
        }
    }

    LaunchedEffect(journey.id, isFinished) {
        if (!isFinished) {
            pathFraction.animateTo(1f, tween(durationMillis = 550))
        }
    }
    LaunchedEffect(journey.id, areStopsRevealed, isFinished) {
        if (areStopsRevealed && !isFinished) {
            stopScales.forEachIndexed { index, scale ->
                launch {
                    delay(index * 80L)
                    scale.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 420f))
                }
            }
        }
    }
    JourneyPathMap(
        path = pathPositions,
        stops = mapStops,
        pathFraction = { pathFraction.value },
        stopScale = { index -> stopScales.getOrNull(index)?.value ?: 1f },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfettiBurst(modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    val confettiColors = remember(colors) {
        listOf(
            colors.reward,
            colors.modeMetro,
            colors.modeTram,
            colors.modeBus,
            colors.modeRail,
            colors.modeFerry,
        )
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis = 800, easing = LinearOutSlowInEasing)) }
    Canvas(modifier = modifier) {
        repeat(ConfettiCount) { index ->
            val angle = 2 * PI * index / ConfettiCount
            val distance = size.width / 2 * progress.value
            drawCircle(
                color = confettiColors[index % confettiColors.size],
                radius = 5.dp.toPx(),
                center = center + Offset((cos(angle) * distance).toFloat(), (sin(angle) * distance).toFloat()),
                alpha = 1f - progress.value,
            )
        }
    }
}

private const val ConfettiCount = 18
