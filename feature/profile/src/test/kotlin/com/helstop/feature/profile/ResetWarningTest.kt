package com.helstop.feature.profile

import com.helstop.core.testing.fixtures.samplePopulatedPlayerProgression
import org.junit.Assert.assertEquals
import org.junit.Test

class ResetWarningTest {
    @Test
    fun saysWhatWillBeLost() {
        val progression = samplePopulatedPlayerProgression()
        assertEquals(
            "You will lose 1 journey, 2 stops, and ${progression.totalXp} XP. This cannot be undone.",
            resetWarning(progression),
        )
        assertEquals(
            "You will lose 14 journeys, 2 stops, and 950 XP. This cannot be undone.",
            resetWarning(progression.copy(journeysCount = 14, totalXp = 950)),
        )
    }
}
