package com.helstop.feature.explore

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import com.helstop.core.designsystem.HelStopMotion
import com.helstop.core.designsystem.rememberReducedMotionEnabled
import kotlin.math.roundToInt

internal enum class ExplorePanelValue { Collapsed, Open }

/** Whether the **Explore Panel** shows its rows or the open list, and how far it is between the two. */
@Stable
internal class ExplorePanelState(initialValue: ExplorePanelValue) {
    /** The offset is the height of the panel as a negative number, so that dragging up opens it. */
    val draggable = AnchoredDraggableState(initialValue)

    /** The height without the open list, or 0 before the first layout. */
    var collapsedHeightPx by mutableIntStateOf(0)
        private set

    val isOpen: Boolean get() = draggable.targetValue == ExplorePanelValue.Open

    /** 0 is collapsed and 1 is open. It changes with every frame of a drag, so read it after composition. */
    val openFraction: Float
        get() {
            val anchors = draggable.anchors
            if (!anchors.hasPositionFor(ExplorePanelValue.Open) || draggable.offset.isNaN()) return 0f
            val collapsed = anchors.positionOf(ExplorePanelValue.Collapsed)
            val distance = anchors.positionOf(ExplorePanelValue.Open) - collapsed
            return if (distance == 0f) 0f else ((draggable.offset - collapsed) / distance).coerceIn(0f, 1f)
        }

    /** Returns the height to use now. [openHeightPx] is null when there is no list to open. */
    fun updateHeights(collapsedHeightPx: Int, openHeightPx: Int?): Int {
        this.collapsedHeightPx = collapsedHeightPx
        val anchors = DraggableAnchors {
            ExplorePanelValue.Collapsed at -collapsedHeightPx.toFloat()
            if (openHeightPx != null) ExplorePanelValue.Open at -openHeightPx.toFloat()
        }
        val target = draggable.targetValue
        draggable.updateAnchors(
            newAnchors = anchors,
            newTarget = if (anchors.hasPositionFor(target)) target else ExplorePanelValue.Collapsed,
        )
        // The spring overshoots a little, and the content does not fit a lower or higher panel.
        return (-draggable.requireOffset()).roundToInt()
            .coerceIn(collapsedHeightPx, openHeightPx ?: collapsedHeightPx)
    }

    suspend fun animateTo(value: ExplorePanelValue, animationSpec: AnimationSpec<Float>) {
        if (draggable.anchors.hasPositionFor(value)) draggable.animateTo(value, animationSpec)
    }

    /** For scrolls that end without a fling, such as those of TalkBack and a mouse wheel. */
    suspend fun settleAfterScroll(animationSpec: AnimationSpec<Float>) {
        if (draggable.isAnimationRunning) return
        val closest = draggable.anchors.closestAnchor(draggable.offset) ?: return
        if (draggable.offset != draggable.anchors.positionOf(closest)) animateTo(closest, animationSpec)
    }

    suspend fun collapseNow() = draggable.snapTo(ExplorePanelValue.Collapsed)

    companion object {
        val Saver = Saver<ExplorePanelState, ExplorePanelValue>(
            save = { it.draggable.targetValue },
            restore = ::ExplorePanelState,
        )
    }
}

@Composable
internal fun rememberExplorePanelState(): ExplorePanelState =
    rememberSaveable(saver = ExplorePanelState.Saver) { ExplorePanelState(ExplorePanelValue.Collapsed) }

@Composable
internal fun explorePanelAnimationSpec(): AnimationSpec<Float> =
    if (rememberReducedMotionEnabled()) snap() else HelStopMotion.snappyTransitionSpring()

/** Lets a drag on the list move the panel: up until it is fully open, and down once the list is at its top. */
internal class ExplorePanelNestedScroll(
    private val state: ExplorePanelState,
    private val animationSpec: AnimationSpec<Float>,
    private val minFlingVelocityPx: Float,
) : NestedScrollConnection {
    private val isFullyOpen: Boolean
        get() = state.draggable.offset <= state.draggable.anchors.minPosition()

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) dragBy(available.y, source) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        dragBy(available.y, source)

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (available.y >= 0f || isFullyOpen) return Velocity.Zero
        settle(available.y)
        return available
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // A tap can move the panel while the list still scrolls. The end of that scroll must not undo it.
        if (!state.draggable.isAnimationRunning) settle(available.y)
        return available
    }

    private fun dragBy(deltaY: Float, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput) {
            Offset(x = 0f, y = state.draggable.dispatchRawDelta(deltaY))
        } else {
            Offset.Zero
        }

    private suspend fun settle(velocityY: Float) {
        val value = when {
            velocityY < -minFlingVelocityPx -> ExplorePanelValue.Open
            velocityY > minFlingVelocityPx -> ExplorePanelValue.Collapsed
            else -> state.draggable.anchors.closestAnchor(state.draggable.offset) ?: return
        }
        state.animateTo(value, animationSpec)
    }
}
