package com.helstop.core.designsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HelStopIconsTest {

    @Test
    fun icons_buildValid24dpVectorsAndReuseSingletonInstances() {
        val iconGetters = listOf(
            "Explore" to { HelStopIcons.Explore },
            "Journeys" to { HelStopIcons.Journeys },
            "Profile" to { HelStopIcons.Profile },
            "Check" to { HelStopIcons.Check },
            "ArrowForward" to { HelStopIcons.ArrowForward },
            "CaretRight" to { HelStopIcons.CaretRight },
            "Back" to { HelStopIcons.Back },
            "OpenExternally" to { HelStopIcons.OpenExternally },
            "CaretUp" to { HelStopIcons.CaretUp },
            "CaretDown" to { HelStopIcons.CaretDown },
            "Recenter" to { HelStopIcons.Recenter },
            "Close" to { HelStopIcons.Close },
            "Location" to { HelStopIcons.Location },
            "Phone" to { HelStopIcons.Phone },
            "Path" to { HelStopIcons.Path },
            "Alert" to { HelStopIcons.Alert },
            "Achieved" to { HelStopIcons.Achieved },
            "Locked" to { HelStopIcons.Locked },
            "Flag" to { HelStopIcons.Flag },
            "Crown" to { HelStopIcons.Crown },
            "Star" to { HelStopIcons.Star },
            "Minus" to { HelStopIcons.Minus },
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
