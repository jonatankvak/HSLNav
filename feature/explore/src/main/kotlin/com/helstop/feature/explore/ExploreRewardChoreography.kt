package com.helstop.feature.explore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.helstop.core.data.progression.ProgressionEngine
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import com.helstop.core.model.PlayerLevel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Choreography beats matching `DESIGN.md` §6.1. */
internal enum class RewardBeat(val startMillis: Long) {
    Path(0L),
    Stops(450L),
    Territories(900L),
    Xp(1_200L),
    Unlocks(1_700L),
}

/**
 * Animated HUD values driven by [ExploreRewardChoreography] during Rewards. Discrete text readouts
 * update via [derivedStateOf] only when integers change; progress bars and the XP sweep read their
 * providers directly in the draw phase to avoid recomposition and double-animation.
 */
@Immutable
internal data class RewardHudOverrides(
    val level: PlayerLevel,
    val levelProgressProvider: () -> Float,
    val xpHighlightSweep: () -> Float?,
    val territory: ExploreCurrentTerritory?,
    val territoryProgressProvider: (() -> Float)?,
)

/**
 * Coordinates the 5-beat reveal across the map, top HUD, and Reward Panel (`DESIGN.md` §6.1), with
 * instant tap-to-skip and Reduced Motion support.
 */
@Stable
internal class ExploreRewardChoreography(
    initialRewards: ExploreRewardsUiState.Ready,
    val reducedMotion: Boolean,
    initialFinished: Boolean,
) {
    /** Updated on recomposition so late-arriving progression (e.g. cold-start Territory) is reflected immediately. */
    var rewards by mutableStateOf(initialRewards)

    var beat by mutableStateOf(if (initialFinished) RewardBeat.Unlocks else RewardBeat.Path)
        internal set

    var isFinished by mutableStateOf(initialFinished)
        internal set

    internal val pathAnim = Animatable(if (initialFinished) 1f else 0f)
    internal val panelSlideAnim = Animatable(if (initialFinished) 1f else 0f)
    internal val territoryAnim = Animatable(if (initialFinished) 1f else 0f)
    internal val xpAnim = Animatable(if (initialFinished) 1f else 0f)
    internal val xpSweepAnim = Animatable(0f)

    val pathProgress: Float get() = if (isFinished) 1f else pathAnim.value
    val pathProgressProvider: () -> Float = { pathProgress }
    val panelSlideFraction: Float get() = if (isFinished) 1f else panelSlideAnim.value
    val revealStops: Boolean get() = isFinished || beat >= RewardBeat.Stops
    val showTerritories: Boolean get() = isFinished || beat >= RewardBeat.Territories
    val showUnlocks: Boolean get() = isFinished || beat >= RewardBeat.Unlocks
    val showConfetti: Boolean get() = isPlayingMotion && beat >= RewardBeat.Unlocks && rewards.hasCelebration

    private val isPlayingMotion: Boolean get() = !isFinished && !reducedMotion
    private val isXpSweepActive: Boolean get() = isPlayingMotion && beat >= RewardBeat.Xp && xpAnim.value < 1f

    val displayedRewardXp: Int by derivedStateOf {
        if (isFinished) rewards.totalXp else (rewards.totalXp * xpAnim.value).roundToInt()
    }

    private val hudLevel: PlayerLevel by derivedStateOf {
        if (isFinished) {
            rewards.newLevel
        } else {
            val total = rewards.previousLevel.totalXp +
                ((rewards.newLevel.totalXp - rewards.previousLevel.totalXp) * xpAnim.value).roundToInt()
            ProgressionEngine.levelForXp(total)
        }
    }

    private val hudTerritory: ExploreCurrentTerritory? by derivedStateOf {
        val fraction = if (isFinished) 1f else territoryAnim.value
        rewards.featuredTerritory?.atFraction(fraction)
    }

    private val levelProgressProvider: () -> Float = {
        if (isFinished) {
            rewards.newLevel.progressFraction
        } else {
            val exactXp = rewards.previousLevel.totalXp +
                (rewards.newLevel.totalXp - rewards.previousLevel.totalXp) * xpAnim.value
            val current = ProgressionEngine.levelForXp(exactXp.toInt())
            val span = (current.nextLevelMinXp - current.currentLevelMinXp).coerceAtLeast(1)
            ((exactXp - current.currentLevelMinXp) / span).coerceIn(0f, 1f)
        }
    }

    private val xpHighlightSweepProvider: () -> Float? = {
        if (isXpSweepActive) xpSweepAnim.value else null
    }

    private val territoryProgressProvider: () -> Float = {
        val fraction = if (isFinished) 1f else territoryAnim.value
        rewards.featuredTerritory?.barProgress(fraction) ?: 0f
    }

    val hudOverrides: RewardHudOverrides by derivedStateOf {
        val territory = hudTerritory
        RewardHudOverrides(
            level = hudLevel,
            levelProgressProvider = levelProgressProvider,
            xpHighlightSweep = xpHighlightSweepProvider,
            territory = territory,
            territoryProgressProvider = if (territory != null) territoryProgressProvider else null,
        )
    }

    fun skip() {
        isFinished = true
        beat = RewardBeat.Unlocks
    }
}

@Composable
internal fun rememberRewardChoreography(
    rewards: ExploreRewardsUiState.Ready,
    reducedMotion: Boolean = rememberReducedMotionEnabled(),
): ExploreRewardChoreography {
    val haptic = LocalHapticFeedback.current
    // Saved across rotation and tab switches so leaving and returning never replays a finished reveal.
    var savedFinished by rememberSaveable(rewards.journeyId) { mutableStateOf(reducedMotion) }
    val choreography = remember(rewards.journeyId, reducedMotion) {
        ExploreRewardChoreography(
            initialRewards = rewards,
            reducedMotion = reducedMotion,
            initialFinished = savedFinished || reducedMotion,
        )
    }
    choreography.rewards = rewards

    LaunchedEffect(choreography, choreography.isFinished) {
        if (choreography.isFinished) {
            savedFinished = true
            choreography.pathAnim.snapTo(1f)
            choreography.panelSlideAnim.snapTo(1f)
            choreography.territoryAnim.snapTo(1f)
            choreography.xpAnim.snapTo(1f)
            return@LaunchedEffect
        }

        // Beat 1 (0–550ms): path draws along the map and Reward Panel slides up.
        launch { choreography.pathAnim.animateTo(1f, tween(PathDurationMs, easing = LinearOutSlowInEasing)) }
        launch { choreography.panelSlideAnim.animateTo(1f, HelStopMotion.snappyTransitionSpring()) }

        // Beat 2 (450–950ms): new stops pop in along the path with names and halo ripples.
        delay(RewardBeat.Stops.startMillis - RewardBeat.Path.startMillis)
        choreography.beat = RewardBeat.Stops
        if (choreography.rewards.newStopCount > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }

        // Beat 3 (900–1300ms): Territory Pill fills up, explored/claimed Territory lights up & row slides in.
        delay(RewardBeat.Territories.startMillis - RewardBeat.Stops.startMillis)
        choreography.beat = RewardBeat.Territories
        launch {
            choreography.territoryAnim.animateTo(1f, tween(TerritoryDurationMs, easing = LinearOutSlowInEasing))
        }

        // Beat 4 (1200–1750ms): Gold XP counter rolls up while Level & XP Pill fills with a highlight sweep.
        delay(RewardBeat.Xp.startMillis - RewardBeat.Territories.startMillis)
        choreography.beat = RewardBeat.Xp
        launch { choreography.xpAnim.animateTo(1f, tween(XpRollDurationMs, easing = LinearOutSlowInEasing)) }
        launch { choreography.xpSweepAnim.animateTo(1f, tween(XpRollDurationMs, easing = LinearOutSlowInEasing)) }

        // Beat 5 (1700–2200ms): remaining rows stamp in; Achievement or new level fires confetti & haptic.
        delay(RewardBeat.Unlocks.startMillis - RewardBeat.Xp.startMillis)
        choreography.beat = RewardBeat.Unlocks
        if (choreography.rewards.hasCelebration) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }

        delay(FinalBeatSettleMs)
        choreography.isFinished = true
    }

    return choreography
}

@Composable
internal fun RewardConfettiBurst(modifier: Modifier = Modifier) {
    val colors = HelStopTheme.colors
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
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = ConfettiDurationMs, easing = LinearOutSlowInEasing))
    }
    Canvas(modifier = modifier) {
        val fraction = progress.value
        val origin = Offset(size.width / 2f, size.height * 0.25f)
        val maxRadius = size.width * 0.45f
        repeat(ConfettiCount) { index ->
            val angle = 2.0 * PI * index / ConfettiCount
            val distance = maxRadius * fraction
            drawCircle(
                color = confettiColors[index % confettiColors.size],
                radius = 5.dp.toPx(),
                center = origin + Offset((cos(angle) * distance).toFloat(), (sin(angle) * distance).toFloat()),
                alpha = (1f - fraction).coerceIn(0f, 1f),
            )
        }
    }
}

private const val PathDurationMs = 550
private const val TerritoryDurationMs = 400
private const val XpRollDurationMs = 550
private const val FinalBeatSettleMs = 500L
private const val ConfettiDurationMs = 500
private const val ConfettiCount = 18
