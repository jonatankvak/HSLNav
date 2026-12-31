package com.proj.hslnav.core.maps

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class TrailTipTest {
    private val points = listOf(Offset(0f, 0f), Offset(10f, 0f), Offset(10f, 20f))

    @Test
    fun theTipMovesAlongTheTrail() {
        assertEquals(TrailTip(0, Offset(0f, 0f)), points.trailTipAt(0f))
        assertEquals(TrailTip(0, Offset(5f, 0f)), points.trailTipAt(0.25f))
        assertEquals(TrailTip(1, Offset(10f, 0f)), points.trailTipAt(0.5f))
        assertEquals(TrailTip(1, Offset(10f, 10f)), points.trailTipAt(0.75f))
        assertEquals(TrailTip(2, Offset(10f, 20f)), points.trailTipAt(1f))
    }

    @Test
    fun theTipStaysOnTheTrailWhenTheAnimationOvershoots() {
        assertEquals(points.first(), points.trailTipAt(-0.1f).position)
        assertEquals(points.last(), points.trailTipAt(1.1f).position)
    }

    @Test
    fun aSinglePointIsItsOwnTip() {
        assertEquals(TrailTip(0, points.first()), points.take(1).trailTipAt(0.5f))
    }
}
