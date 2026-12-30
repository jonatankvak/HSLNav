package com.proj.hslnav.core.designsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HslNavIconsTest {

    @Test
    fun icons_buildValid24dpVectorsAndReuseSingletonInstances() {
        val iconGetters = listOf(
            "Explore" to { HslNavIcons.Explore },
            "Journeys" to { HslNavIcons.Journeys },
            "Profile" to { HslNavIcons.Profile },
            "Check" to { HslNavIcons.Check },
            "ArrowForward" to { HslNavIcons.ArrowForward },
            "Recenter" to { HslNavIcons.Recenter },
            "Close" to { HslNavIcons.Close },
            "Retry" to { HslNavIcons.Retry },
        )

        iconGetters.forEach { (label, getter) ->
            val first = getter()
            val second = getter()
            assertSame("$label must reuse cached ImageVector instance", first, second)
            assertEquals("$label defaultWidth", 24.dp, first.defaultWidth)
            assertEquals("$label defaultHeight", 24.dp, first.defaultHeight)
            assertEquals("$label viewportWidth", 256f, first.viewportWidth)
            assertEquals("$label viewportHeight", 256f, first.viewportHeight)
            assertTrue("$label must contain vector path nodes", first.root.size > 0)
        }
    }
}
