package com.helstop.core.maps

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.compose.util.DpPadding

class JourneyFitPaddingTest {
    private val squareMap = DpSize(400.dp, 380.dp)
    private val lowMap = DpSize(800.dp, 180.dp)
    private val safeArea = PaddingValues.Absolute(left = 10.dp, top = 30.dp, right = 20.dp)

    @Test
    fun aSquareMapKeepsTheJourneyBelowTheButtonAndAboveTheCredits() {
        assertEquals(
            DpPadding(left = 34.dp, top = 105.dp, right = 44.dp, bottom = 64.dp),
            fitPadding(squareMap),
        )
    }

    @Test
    fun theMapOfJourneyDetailsKeepsTheJourneyBesideTheButtonAndAboveTheCredits() {
        assertEquals(
            DpPadding(left = 85.dp, top = 54.dp, right = 44.dp, bottom = 64.dp),
            fitPadding(DpSize(360.dp, 300.dp)),
        )
    }

    @Test
    fun aLowMapKeepsTheJourneyBesideTheButton() {
        assertEquals(
            DpPadding(left = 85.dp, top = 54.dp, right = 44.dp, bottom = 24.dp),
            fitPadding(lowMap),
        )
    }

    @Test
    fun theButtonIsOnTheRightInRightToLeftLayouts() {
        assertEquals(
            DpPadding(left = 34.dp, top = 54.dp, right = 95.dp, bottom = 24.dp),
            fitPadding(lowMap, direction = LayoutDirection.Rtl),
        )
    }

    @Test
    fun withoutAButtonOnlyTheSafeAreaAndCreditsAreKeptClear() {
        assertEquals(
            DpPadding(left = 34.dp, top = 54.dp, right = 44.dp, bottom = 64.dp),
            fitPadding(squareMap, hasTopStartButton = false),
        )
        assertEquals(
            DpPadding(left = 34.dp, top = 54.dp, right = 44.dp, bottom = 24.dp),
            fitPadding(lowMap, hasTopStartButton = false),
        )
    }

    private fun fitPadding(
        mapSize: DpSize,
        direction: LayoutDirection = LayoutDirection.Ltr,
        hasTopStartButton: Boolean = true,
    ) = journeyFitPadding(mapSize, safeArea, direction, hasTopStartButton)
}
