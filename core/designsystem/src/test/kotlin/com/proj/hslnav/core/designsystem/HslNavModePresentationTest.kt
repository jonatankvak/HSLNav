package com.proj.hslnav.core.designsystem

import com.proj.hslnav.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Test

class HslNavModePresentationTest {

    @Test
    fun compactLabel_shortensCommuterRail() {
        assertEquals(
            mapOf(
                TransitMode.BUS to "Bus",
                TransitMode.TRAM to "Tram",
                TransitMode.METRO to "Metro",
                TransitMode.COMMUTER_RAIL to "Rail",
                TransitMode.FERRY to "Ferry",
                TransitMode.OTHER to "Other",
            ),
            TransitMode.entries.associateWith { it.compactLabel },
        )
    }

    @Test
    fun fullLabel_differsFromCompactLabelOnlyForCommuterRail() {
        assertEquals("Commuter Rail", TransitMode.COMMUTER_RAIL.fullLabel)
        (TransitMode.entries - TransitMode.COMMUTER_RAIL).forEach { mode ->
            assertEquals(mode.compactLabel, mode.fullLabel)
        }
    }

    @Test
    fun badgeCode_isOneDistinctLetterPerMode() {
        assertEquals(
            mapOf(
                TransitMode.BUS to "B",
                TransitMode.TRAM to "T",
                TransitMode.METRO to "M",
                TransitMode.COMMUTER_RAIL to "R",
                TransitMode.FERRY to "F",
                TransitMode.OTHER to "H",
            ),
            TransitMode.entries.associateWith { it.badgeCode },
        )
    }
}
