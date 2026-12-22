package com.proj.hslnav.feature.journey

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.proj.hslnav.core.designsystem.HslNavMotion
import com.proj.hslnav.core.designsystem.HslNavPrimaryButton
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
    onBackToMap: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JourneyRevealViewModel = hiltViewModel(),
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
        )
    }
}

@Composable
internal fun JourneyRevealScreen(
    journey: Journey,
    rewards: JourneyRewardSummary,
    onBackToMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val haptic = LocalHapticFeedback.current
    var beat by remember { mutableStateOf(RevealBeat.Path) }
    // Set by a tap, by the last beat, or right away with reduced motion. Saved so that rotating the
    // device does not replay the reveal.
    var isFinished by rememberSaveable { mutableStateOf(reducedMotion) }

    LaunchedEffect(isFinished) {
        if (isFinished) return@LaunchedEffect
        playBeats(rewards, haptic) { beat = it }
        isFinished = true
    }

    fun isRevealed(revealBeat: RevealBeat) = isFinished || beat >= revealBeat

    JourneyScreenLayout(
        modifier = modifier.pointerInput(Unit) { detectTapGestures { isFinished = true } },
        footer = { BackToMapButton(onBackToMap) },
    ) {
        JourneyScreenHeader(title = "Journey complete!", subtitle = journey.title)
        RevealMap(
            journey = journey,
            newLocationIds = rewards.newlyDiscoveredLocations.map(TransitLocation::id).toSet(),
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
            XpEarned(rewards, isRevealed(RevealBeat.Xp), isFinished)
        }
        if (rewards.newlyUnlockedAchievements.isNotEmpty() || rewards.completedChallenges.isNotEmpty()) {
            RevealSection(
                isRevealed = isRevealed(RevealBeat.Achievements),
                isFinished = isFinished,
                initialScale = 1.6f,
                animationSpec = spring(dampingRatio = 0.45f),
            ) {
                Unlocks(rewards.newlyUnlockedAchievements, rewards.completedChallenges)
                if (rewards.newlyUnlockedAchievements.isNotEmpty() && beat >= RevealBeat.Achievements && !isFinished) {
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

/** Fades and scales [content] in. The space is reserved from the start so nothing jumps. */
@Composable
private fun RevealSection(
    isRevealed: Boolean,
    isFinished: Boolean,
    modifier: Modifier = Modifier,
    initialScale: Float = 0.9f,
    animationSpec: FiniteAnimationSpec<Float> = HslNavMotion.snappyTransitionSpring(),
    content: @Composable BoxScope.() -> Unit,
) {
    val animated by animateFloatAsState(if (isRevealed) 1f else 0f, animationSpec, label = "RevealSection")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val progress = if (isFinished) 1f else animated
                val scale = initialScale + (1f - initialScale) * progress
                alpha = progress.coerceIn(0f, 1f)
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
    val pathFraction = remember { Animatable(0f) }
    val stopScales = remember { journey.visitedStops.map { Animatable(0f) } }
    LaunchedEffect(isFinished) {
        if (!isFinished) pathFraction.animateTo(1f, tween(durationMillis = 550))
    }
    LaunchedEffect(areStopsRevealed, isFinished) {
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
        path = journey.path.map { it.position },
        stops = journey.visitedStops.map { stop ->
            JourneyMapStop(
                position = stop.stopPosition,
                mode = stop.modes.dominantTransitMode(),
                isNewDiscovery = stop.transitLocationId in newLocationIds,
            )
        },
        pathFraction = { if (isFinished) 1f else pathFraction.value },
        stopScale = { index -> if (isFinished) 1f else stopScales[index].value },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConfettiBurst(modifier: Modifier = Modifier) {
    val colors = HslNavTheme.colors
    val confettiColors = listOf(
        colors.reward,
        colors.modeMetro,
        colors.modeTram,
        colors.modeBus,
        colors.modeRail,
        colors.modeFerry,
    )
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
